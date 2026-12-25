package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Поиск готовых и достижимых встреч. Одна ветвь сохраняет точное состояние всех своих стеков. */
final class KnightChain {
    private static final int WIDTH = 4;
    private final KnightDirect direct;
    private final List<UnitId> candidates;
    private final Set<Preparation> preparations = new LinkedHashSet<>();

    KnightChain(KnightDirect direct, List<UnitId> candidates) {
        this.direct = direct;
        this.candidates = candidates;
    }

    Optional<KnightSchedule> search(KnightProjection initial, UnitId carrier) {
        var frontier = List.of(new Leg(initial, carrier, Set.of(carrier)));
        var best = Optional.<KnightSchedule>empty();
        for (int depth = 0; depth < candidates.size(); depth++) {
            var expanded = new ArrayList<Leg>();
            for (var branch : frontier) {
                expanded.addAll(expand(branch));
            }
            frontier = expanded.stream().sorted(order()).limit(WIDTH).toList();
            if (frontier.isEmpty()) {
                break;
            }
            for (var branch : frontier) {
                best = prefer(best, direct.complete(branch.state(), branch.carrier()));
            }
        }
        return best;
    }

    private List<Leg> expand(Leg branch) {
        var result = new ArrayList<Leg>();
        var state = branch.state();
        for (var group : state.groups(branch.carrier())) {
            var waypoint = direct.waypoint(state, branch.carrier(), group);
            for (var ship : candidates) {
                if (!branch.used().contains(ship)) {
                    meetings(branch, group, ship, waypoint, result);
                }
            }
        }
        return result;
    }

    private void meetings(Leg branch, Set<UnitId> group, UnitId next, Optional<Cell> waypoint, List<Leg> result) {
        var present = branch.state().location(next);
        join(branch, group, next, present, result);
        var from = branch.state().location(branch.state().knight);
        var near = new Cell(present.x() + Integer.signum(from.x() - present.x()),
                present.y() + Integer.signum(from.y() - present.y()));
        var sites = new LinkedHashSet<Cell>();
        sites.add(near);
        waypoint.ifPresent(sites::add);
        sites.remove(present);
        for (var cell : sites) {
            if (!cell.equals(from) && branch.state().board.map().contains(cell)
                    && reachable(branch.state(), branch.carrier(), cell)) {
                preparations.add(new Preparation(next, cell));
                join(branch, group, next, cell, result);
            }
        }
    }

    private void join(Leg branch, Set<UnitId> group, UnitId next, Cell meeting, List<Leg> result) {
        var source = branch.state();
        if (!reachable(source, branch.carrier(), meeting) || !reachable(source, next, meeting)) {
            return;
        }
        var state = source.copy();
        if (!state.location(next).equals(meeting) && !state.move(next, Set.of(next), meeting, true, false)) {
            return;
        }
        if (!state.location(state.knight).equals(meeting)
                && !state.move(branch.carrier(), group, meeting, false, false)) {
            return;
        }
        // Сама пересадка бесплатна. Новый приказ ещё проверит опору уходящих и оставшихся.
        if (state.board.unit(next).remainingMovement() > 0) {
            var used = new HashSet<>(branch.used());
            used.add(next);
            state.carriers.add(next);
            result.add(new Leg(state, next, Set.copyOf(used)));
        }
    }

    /** Геометрическая нижняя оценка до обращения к полному поиску P03. */
    private boolean reachable(KnightProjection state, UnitId carrier, Cell meeting) {
        return distance(state.location(carrier), meeting) <= state.board.unit(carrier).remainingMovement();
    }

    List<Preparation> preparations() {
        return List.copyOf(preparations);
    }

    private Comparator<Leg> order() {
        return Comparator.comparingInt((Leg branch) -> distance(branch.state().location(branch.state().knight),
                        direct.target()))
                .thenComparing(Comparator.comparingInt((Leg branch) ->
                        branch.state().board.unit(branch.carrier()).remainingMovement()).reversed())
                .thenComparingInt(branch -> branch.state().steps.size())
                .thenComparing(Leg::carrier);
    }

    private static int distance(Cell from, Cell to) {
        return Math.max(Math.abs(from.x() - to.x()), Math.abs(from.y() - to.y()));
    }

    static Optional<KnightSchedule> prefer(Optional<KnightSchedule> old, Optional<KnightSchedule> proposal) {
        if (old.isEmpty()) {
            return proposal;
        }
        return proposal.filter(candidate -> KnightSchedule.ORDER.compare(candidate, old.orElseThrow()) < 0)
                .or(() -> old);
    }

    record Preparation(UnitId carrier, Cell meeting) {
    }

    private record Leg(KnightProjection state, UnitId carrier, Set<UnitId> used) {
    }
}
