package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.approach.RouteReplay;
import com.kniazkov.war.ai.ferry.ArrivalPlan;
import java.util.Optional;
import java.util.stream.Collectors;

/** Проверяет расписание P07 на полной общей условной позиции, а не только на маршрутной проекции. */
final class TransportReplay {
    private TransportReplay() {
    }

    static Optional<PresumedMove> apply(MoveQuery query, ArrivalPlan plan) {
        if (plan.round() != 0 || plan.steps().isEmpty()) {
            return Optional.empty();
        }
        var model = query.position();
        var excluded = query.excluded().stream().map(model.roster()::local).flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableSet());
        var replay = new RouteReplay(model, excluded);
        if (!replay.reserve(plan.carriers())) {
            return Optional.empty();
        }
        for (var step : plan.steps()) {
            if (!replay.move(step)) {
                return Optional.empty();
            }
        }
        var target = model.site(query.target());
        var arrived = replay.position().roster().stack(target).stream().map(fighter -> fighter.model().id())
                .filter(id -> model.roster().fighter(id).filter(fighter -> !fighter.cell().equals(target)).isPresent())
                .collect(Collectors.toUnmodifiableSet());
        if (!arrived.equals(plan.arrived()) || !allArrived(query, replay, target)) {
            return Optional.empty();
        }
        return Optional.of(new PresumedMove(replay.position(), replay.steps(), replay.resources()));
    }

    private static boolean allArrived(MoveQuery query, RouteReplay replay, com.kniazkov.war.core.map.Cell target) {
        return query.members().stream().allMatch(ref -> replay.position().roster().fighter(ref)
                .filter(fighter -> target.equals(fighter.cell())).isPresent());
    }
}
