package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.turn.Computation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Равномерный поиск P03 с теми же переходами, но без объектов меток в горячем цикле. */
final class UniformArenaSearch {
    private final UniformRouteGrid grid;
    private final UniformArena arena;
    private final int origin;
    private final int target;
    private final boolean approach;
    private final Kind kind;
    private long serial;

    UniformArenaSearch(RouteCells rules, Kind kind, Set<Cell> previous, TravelParty.UniformPace pace,
                       UniformWorkspace workspace) {
        grid = new UniformRouteGrid(rules, pace, previous, workspace);
        arena = workspace.arena();
        origin = grid.index(rules.group().origin());
        target = grid.index(rules.target());
        approach = rules.approach();
        this.kind = kind;
    }

    Result find() {
        if (origin == target) {
            return new Result(Status.COMPLETE, List.of());
        }
        if (!arena.accept(origin, UniformArena.NONE, 0, 0, 0, serial++)) {
            return new Result(Status.OVERFLOW, List.of());
        }
        return search();
    }

    private Result search() {
        int winner = UniformArena.NONE;
        while (!arena.heap().isEmpty()) {
            Computation.checkpoint();
            int path = arena.heap().remove();
            if (winner != UniformArena.NONE && arena.cost(path) > arena.cost(winner)) {
                break;
            }
            // Тождество строки, а не равенство свойств: устаревший предок ещё нужен потомкам.
            if (arena.best(arena.cell(path)) != path) {
                continue;
            }
            if (arena.cell(path) == target) {
                winner = better(path, winner);
            } else {
                var status = expand(path);
                if (status != Status.COMPLETE) {
                    return new Result(status, List.of());
                }
            }
        }
        return new Result(Status.COMPLETE, winner == UniformArena.NONE ? List.of() : route(winner));
    }

    private int better(int path, int winner) {
        return winner == UniformArena.NONE || arena.comparePreference(path, winner) < 0 ? path : winner;
    }

    private Status expand(int path) {
        int count = grid.neighbors(arena.cell(path));
        for (int index = 0; index < count; index++) {
            var status = visit(path, grid.neighbor(index));
            if (status != Status.COMPLETE) {
                return status;
            }
        }
        return Status.COMPLETE;
    }

    private Status visit(int path, int next) {
        if (next == target && approach) {
            if (kind != Kind.APPROACH || grid.ground(arena.cell(path))) {
                return candidate(path, next, arena.cost(path), arena.benefit(path), arena.overlap(path),
                        arena.best(next));
            }
            return Status.COMPLETE;
        }
        return ordinary(path, next);
    }

    private Status ordinary(int path, int next) {
        int known = arena.best(next);
        // То же отсечение положительного повторного шага, что и в объектной версии.
        if (known != UniformArena.NONE && arena.cost(known) <= arena.cost(path)) {
            return Status.COMPLETE;
        }
        int price = grid.price(next);
        if (price == TravelParty.UniformPace.UNPROVEN) {
            return Status.UNPROVEN;
        }
        if (price > 0) {
            return candidate(path, next, arena.cost(path) + price, arena.benefit(path) | grid.benefit(next),
                    arena.overlap(path) + grid.overlap(next), known);
        }
        return Status.COMPLETE;
    }

    private Status candidate(int path, int next, int cost, int benefit, int overlap, int known) {
        // Даже отвергнутый кандидат занимает номер, сохраняя порядок исходной очереди.
        long number = serial++;
        if (known == UniformArena.NONE || arena.comparePreference(known, cost, benefit, overlap) > 0) {
            return arena.accept(next, path, cost, benefit, overlap, number) ? Status.COMPLETE : Status.OVERFLOW;
        }
        return Status.COMPLETE;
    }

    private List<Cell> route(int winner) {
        var result = new ArrayList<Cell>();
        for (int row = winner; arena.parent(row) != UniformArena.NONE; row = arena.parent(row)) {
            result.add(grid.cell(arena.cell(row)));
        }
        Collections.reverse(result);
        return List.copyOf(result);
    }

    enum Status {
        COMPLETE, UNPROVEN, OVERFLOW
    }

    record Result(Status status, List<Cell> route) {
    }
}
