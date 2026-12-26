package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.approach.RouteReplay;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteForecast;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Прямой маршрут P03 проверяется той же процедурой, что и отдельные приказы перевозки. */
final class DirectMoveReplay {
    private final RouteReplay replay;
    private final Set<UnitId> ids;

    DirectMoveReplay(PresumedPosition position, Set<FighterRef> members) {
        replay = new RouteReplay(position, Set.of());
        ids = members.stream().map(ref -> position.roster().local(ref).orElseThrow())
                .collect(Collectors.toUnmodifiableSet());
    }

    Optional<PresumedMove> replay(Cell from, RouteForecast route) {
        var current = from;
        for (var raw : route.path()) {
            var next = replay.position().site(raw);
            if (!replay.enter(current, next, ids)) {
                return Optional.empty();
            }
            current = next;
        }
        // Исходный общий прогноз и последовательность отдельных шагов должны
        // оставлять одинаковый запас каждого участника.
        var balances = route.lastStep().orElseThrow().after();
        if (ids.stream().anyMatch(id -> replay.position().roster().fighter(id).orElseThrow()
                .model().remainingMovement() != balances.get(id))) {
            return Optional.empty();
        }
        return Optional.of(new PresumedMove(replay.position(), replay.steps(), replay.resources()));
    }
}
