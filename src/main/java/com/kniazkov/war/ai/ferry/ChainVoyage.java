package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Выбирает встречи вдоль маршрута P03; одна подготовленная локация назначается одному судну. */
final class ChainVoyage {
    private final FerryQuery query;
    private final DirectVoyage direct;
    private final List<Cell> path;
    private final List<UnitId> spare;

    ChainVoyage(FerryQuery query, List<Cell> path, List<UnitId> spare) {
        this.query = query;
        direct = new DirectVoyage(query);
        this.path = path;
        this.spare = spare;
    }

    Optional<FerrySchedule> sail(FleetProjection initial) {
        if (query.cargo().size() > UnitStack.FIELD_LIMIT - 2) {
            return direct.complete(initial, query.carrier());
        }
        var state = initial;
        var carrier = query.carrier();
        Set<UnitId> used = new HashSet<>();
        used.add(carrier);
        while (!state.location(carrier).equals(query.berth())) {
            int origin = path.indexOf(state.location(carrier));
            if (origin < 0 || state.points(carrier) >= path.size() - 1 - origin) {
                break;
            }
            var candidate = meeting(state, carrier, origin, used);
            if (candidate == null) {
                break;
            }
            carrier = candidate.ship();
            state = candidate.state();
            used.add(carrier);
        }
        return direct.complete(state, carrier);
    }

    private Candidate meeting(FleetProjection state, UnitId carrier, int origin, Set<UnitId> used) {
        Candidate best = null;
        int reach = Math.min(path.size() - 2, origin + state.points(carrier));
        for (UnitId ship : spare) {
            if (!used.contains(ship)) {
                best = bestMeeting(state, carrier, origin, reach, ship, best);
            }
        }
        return best;
    }

    private Candidate bestMeeting(FleetProjection state, UnitId carrier, int origin, int reach, UnitId ship,
                                  Candidate previous) {
        var best = previous;
        for (int index = reach; index > origin; index--) {
            var cell = path.get(index);
            int steps = geometry(state.location(ship), cell);
            int optimistic = index + state.points(ship) - steps;
            if (useful(state.points(ship), steps, origin + state.points(carrier), optimistic, best)) {
                var attempt = tryMeeting(state, carrier, ship, cell, index);
                if (attempt != null && attempt.reach() > origin + state.points(carrier) && attempt.better(best)) {
                    best = attempt;
                }
            }
        }
        return best;
    }

    private static boolean useful(int points, int steps, int directReach, int optimistic, Candidate best) {
        if (steps > points || optimistic <= directReach) {
            return false;
        }
        // Нижняя геометрическая оценка позволяет не запускать дорогой P03 для проигрывающей встречи.
        return best == null || optimistic > best.reach()
                || optimistic == best.reach() && steps == 0 && best.preparation() > 0;
    }

    private Candidate tryMeeting(FleetProjection source, UnitId carrier, UnitId ship, Cell cell, int index) {
        var state = source.copy();
        int prep = state.steps.size();
        if (!state.location(ship).equals(cell)
                && !state.move(FerryStep.Kind.PREPARE, ship, Set.of(ship), cell)) {
            return null;
        }
        prep = state.steps.size() - prep;
        if (state.points(ship) == 0 || !state.move(FerryStep.Kind.SAIL, carrier, direct.loaded(carrier), cell)) {
            return null;
        }
        return new Candidate(ship, index + state.points(ship), prep, state);
    }

    FleetProjection prepare(FleetProjection initial) {
        var state = initial.copy();
        var assigned = new HashSet<UnitId>();
        int pace = state.board.unit(query.carrier()).type().movement();
        for (int index = pace; index < path.size() - 1; index += pace) {
            var chosen = preparation(state, path.get(index), assigned);
            if (chosen == null) {
                break;
            }
            assigned.add(chosen.ship());
            state = chosen.state();
        }
        state.advance();
        return state;
    }

    private Preparation preparation(FleetProjection state, Cell meeting, Set<UnitId> assigned) {
        Preparation best = null;
        for (var ship : spare) {
            int lower = geometry(state.location(ship), meeting);
            if (!assigned.contains(ship) && lower <= state.points(ship) && (best == null || lower < best.cost())) {
                var attempt = prepareShip(state, ship, meeting);
                if (attempt != null && (best == null || attempt.cost() < best.cost())) {
                    best = attempt;
                }
            }
        }
        return best;
    }

    private Preparation prepareShip(FleetProjection state, UnitId ship, Cell meeting) {
        var attempt = state.copy();
        int before = state.points(ship);
        if (attempt.location(ship).equals(meeting)
                || attempt.move(FerryStep.Kind.PREPARE, ship, Set.of(ship), meeting)) {
            return new Preparation(ship, before - attempt.points(ship), attempt);
        }
        return null;
    }

    private static int geometry(Cell from, Cell to) {
        return Math.max(Math.abs(from.x() - to.x()), Math.abs(from.y() - to.y()));
    }

    private record Preparation(UnitId ship, int cost, FleetProjection state) {
    }

    private record Candidate(UnitId ship, int reach, int preparation, FleetProjection state) {
        boolean better(Candidate other) {
            return other == null || reach > other.reach || reach == other.reach && preparation < other.preparation;
        }
    }
}
