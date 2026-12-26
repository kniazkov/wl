package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.ferry.AssaultPlan;
import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Повторная проверка подхода и последнего удара на общей модели движения. */
final class ApproachReplay {
    private final ApproachQuery query;
    private final RouteReplay replay;

    ApproachReplay(ApproachQuery query, Set<UnitId> excluded) {
        this.query = query;
        replay = new RouteReplay(query.position(), excluded);
    }

    Optional<PresumedApproach> replay(AssaultPlan plan) {
        if (plan.steps().isEmpty() || !replay.reserve(plan.carriers())) {
            return Optional.empty();
        }
        for (var step : plan.steps().subList(0, plan.steps().size() - 1)) {
            if (!replay.move(step)) {
                return Optional.empty();
            }
        }
        var last = plan.steps().getLast();
        return attack(last) ? Optional.of(new PresumedApproach(replay.position(), replay.steps(), replay.carriers()))
                : Optional.empty();
    }

    private boolean attack(AssaultStep step) {
        var position = replay.position();
        var members = step.members().stream().map(position.roster()::reference).flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableSet());
        if (!step.to().equals(position.site(query.target())) || !members.containsAll(query.members())
                || replay.attack(step).isEmpty()) {
            return false;
        }
        try {
            // Общие правила боя дополнительно проверяют соседство, опору, состав и оплату.
            position.battle(step.from(), members, step.to());
        } catch (IllegalArgumentException ex) {
            return false;
        }
        return true;
    }
}
