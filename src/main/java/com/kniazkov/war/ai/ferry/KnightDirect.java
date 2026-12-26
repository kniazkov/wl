package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Завершает путь на одном носителе или высаживает рыцаря с корабля. */
record KnightDirect(Cell target) {
    Optional<KnightSchedule> complete(KnightProjection state, UnitId carrier) {
        var plans = new ArrayList<KnightSchedule>();
        for (var group : state.groups(carrier)) {
            if (state.ship(carrier) && !state.board.map().waterway(target)) {
                land(state, carrier, group, plans);
            } else {
                var voyage = state.copy();
                if (travel(voyage, carrier, group, target)) {
                    plans.add(voyage.finish(group));
                }
            }
        }
        return plans.stream().min(KnightSchedule.ORDER);
    }

    private void land(KnightProjection state, UnitId ship, Set<UnitId> group, List<KnightSchedule> plans) {
        for (var cell : state.board.neighbors(target)) {
            if (!state.board.map().waterway(cell)) {
                continue;
            }
            var voyage = state.copy();
            var knight = Set.of(state.knight);
            if (travel(voyage, ship, group, cell) && travel(voyage, ship, knight, target)) {
                plans.add(voyage.finish(knight));
            }
        }
    }

    private boolean travel(KnightProjection state, UnitId carrier, Set<UnitId> group, Cell goal) {
        int limit = state.board.map().size();
        for (int trial = 0; trial <= limit * limit; trial++) {
            if (state.location(state.knight).equals(goal)) {
                return true;
            }
            var forecast = state.route(group, goal);
            if (forecast.status() != Status.REACHED
                    || forecast.pauses().stream().anyMatch(pause -> !pause.cell().equals(goal))) {
                return false;
            }
            if (FleetProjection.ready(forecast)) {
                // Тот же состав, цель и проекция: между поиском и этим действием нет мутации.
                return state.applyReady(carrier, group, goal, false, true, forecast);
            }
            if (!partial(state, carrier, group, forecast.stops().getFirst().cell())) {
                return false;
            }
            state.advance();
        }
        return false;
    }

    private boolean partial(KnightProjection state, UnitId carrier, Set<UnitId> group, Cell stop) {
        return state.location(state.knight).equals(stop) || state.move(carrier, group, stop, false, false);
    }

    Optional<Cell> waypoint(KnightProjection state, UnitId carrier, Set<UnitId> group) {
        var route = state.route(group, target);
        return route.status() == Status.REACHED && !route.stops().isEmpty()
                ? Optional.of(route.stops().getFirst().cell()) : Optional.empty();
    }
}
