package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Поиск пути с отдельными остатками очков смешанного отряда на каждой развилке. */
public final class RouteSearch {
    private final Detachment group;
    private final Board board;
    private final Cell target;
    private final TravelParty party;
    private final Set<Cell> previous;
    private final OrderGoal.Kind kind;
    private final boolean approach;
    private final Map<Cell, List<Path>> best = new HashMap<>();
    private final PriorityQueue<Path> queue;
    private long serial;

    /**
     * Создаёт поиск от текущего положения выбранной группы.
     * @param group состав
     * @param target место назначения
     * @param kind назначение последнего шага
     * @param previous остаток старого маршрута при обходе препятствия
     */
    public RouteSearch(Detachment group, Cell target, OrderGoal.Kind kind, List<Cell> previous) {
        this.group = group;
        board = group.board();
        this.target = target;
        this.kind = kind;
        this.previous = new HashSet<>(previous);
        party = new TravelParty(board.world().rules().units(), group.units());
        approach = kind == OrderGoal.Kind.APPROACH || board.hostile(target, group.side()) || board.guarded(target);
        queue = new PriorityQueue<>(Comparator.comparingInt(this::metric)
                .thenComparingInt(Path::cost).thenComparingLong(Path::serial));
    }

    /** {@return последовательность мест вплоть до цели или пустой список при отсутствии пути} */
    public List<Cell> find() {
        if (group.origin().equals(target)) {
            return List.of();
        }
        enqueue(new Path(group.origin(), null, party.initial(), 0, 0, 0, 0, serial++));
        Path winner = null;
        while (!queue.isEmpty()) {
            var path = queue.remove();
            if (winner != null && metric(path) > metric(winner)) {
                break;
            }
            if (best.get(path.cell()).stream().noneMatch(entry -> entry == path)) {
                continue;
            }
            if (path.cell().equals(target)) {
                winner = better(path, winner);
            } else {
                expand(path);
            }
        }
        return winner == null ? List.of() : winner.route();
    }

    private Path better(Path path, Path winner) {
        return winner == null || compare(path, winner) < 0 ? path : winner;
    }

    private void expand(Path path) {
        for (var cell : board.neighbors(path.cell())) {
            var next = board.site(cell);
            if (next.equals(target) && approach) {
                if (kind != OrderGoal.Kind.APPROACH || board.world().map().hasGround(path.cell())) {
                    enqueue(new Path(next, path, path.points(), path.round(), path.cost(),
                            path.benefit(), path.overlap(), serial++));
                }
            } else if (passable(next) && !path.repeats(next)) {
                party.step(board.world().map(), next, path.points()).ifPresent(step ->
                        enqueue(new Path(next, path, step.remaining(), path.round() + (step.nextRound() ? 1 : 0),
                                path.cost() + step.cost(), path.benefit() | benefit(next),
                                path.overlap() + (previous.contains(next) ? 1 : 0), serial++)));
            }
        }
    }

    private boolean passable(Cell next) {
        if (next.equals(target)) {
            return !approach;
        }
        return !board.hostile(next, group.side()) && !board.guarded(next)
                && board.fits(next, group.ids().size()) && board.supports(next, group.units());
    }

    private int benefit(Cell cell) {
        var world = board.world();
        var object = world.map().objectAt(cell);
        if (object.isEmpty()) {
            return 0;
        }
        return switch (object.orElseThrow().type()) {
            case TEMPLE -> group.units().stream().anyMatch(unit ->
                    unit.strength() < 9 && !unit.temples().contains(cell)) ? 2 : 0;
            case LIBRARY -> group.knight() && !world.snapshot().libraryAccess().contains(group.side()) ? 1 : 0;
            default -> 0;
        };
    }

    private int metric(Path path) {
        return party.uniform() ? path.cost() : path.round();
    }

    private int compare(Path left, Path right) {
        return Comparator.comparingInt(this::metric)
                .thenComparing(Comparator.comparingInt(Path::overlap).reversed())
                .thenComparing(Comparator.comparingInt(Path::benefit).reversed())
                .thenComparingInt(Path::cost).compare(left, right);
    }

    private void enqueue(Path path) {
        var paths = best.computeIfAbsent(path.cell(), ignored -> new ArrayList<>());
        if (paths.stream().anyMatch(other -> dominates(other, path))) {
            return;
        }
        paths.removeIf(other -> dominates(path, other));
        paths.add(path);
        queue.add(path);
    }

    private boolean dominates(Path first, Path second) {
        if (party.uniform() || first.cell().equals(target)) {
            return compare(first, second) <= 0;
        }
        if (first.round() != second.round()) {
            return first.round() < second.round();
        }
        if (compare(first, second) > 0) {
            return false;
        }
        for (int i = 0; i < first.points().size(); i++) {
            if (first.points().get(i) < second.points().get(i)) {
                return false;
            }
        }
        return true;
    }

    private record Path(Cell cell, Path parent, List<Integer> points, int round, int cost,
                        int benefit, int overlap, long serial) {
        boolean repeats(Cell next) {
            for (var path = this; path != null && path.round == round; path = path.parent) {
                if (path.cell.equals(next)) {
                    return true;
                }
            }
            return false;
        }

        List<Cell> route() {
            var result = new ArrayList<Cell>();
            for (var path = this; path.parent != null; path = path.parent) {
                result.add(path.cell);
            }
            Collections.reverse(result);
            return List.copyOf(result);
        }
    }
}
