package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** Исполнение прямой альтернативы и завершение водного участка любой цепочки. */
record DirectVoyage(FerryQuery query) {
    Set<UnitId> loaded(UnitId carrier) {
        var ids = new HashSet<>(query.cargo());
        ids.add(carrier);
        return Set.copyOf(ids);
    }

    Optional<FerrySchedule> complete(FleetProjection state, UnitId carrier) {
        if (!sail(state, carrier)) {
            return Optional.empty();
        }
        int berth = state.round;
        var route = state.route(query.cargo(), query.bank());
        if (route.status() != Status.REACHED) {
            return Optional.empty();
        }
        if (!FleetProjection.ready(route)) {
            state.advance();
        }
        return state.move(FerryStep.Kind.LAND, carrier, query.cargo(), query.bank())
                ? Optional.of(state.finish(berth)) : Optional.empty();
    }

    private boolean sailStep(FleetProjection state, UnitId carrier, Set<UnitId> group, RouteForecast forecast) {
        Cell next = FleetProjection.ready(forecast) ? query.berth() : forecast.stops().getFirst().cell();
        var pause = forecast.pauses().stream().filter(visit -> visit.round() == 0).findFirst();
        if (pause.isPresent()) {
            next = pause.orElseThrow().cell();
        }
        if (!next.equals(state.location(carrier)) && !state.move(FerryStep.Kind.SAIL, carrier, group, next)) {
            return false;
        }
        if (!state.location(carrier).equals(query.berth()) && pause.isEmpty()) {
            state.advance();
        }
        return true;
    }

    private boolean sail(FleetProjection state, UnitId carrier) {
        var group = loaded(carrier);
        int size = state.board.map().size();
        for (int attempt = 0; attempt <= size * size; attempt++) {
            if (state.location(carrier).equals(query.berth())) {
                return true;
            }
            var forecast = state.route(group, query.berth());
            if (forecast.status() != Status.REACHED) {
                return false;
            }
            if (!sailStep(state, carrier, group, forecast)) {
                return false;
            }
        }
        return false;
    }
}
