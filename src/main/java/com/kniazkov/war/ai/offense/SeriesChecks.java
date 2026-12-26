package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.SeriesAction;
import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.rules.movement.MovementAllowance;
import java.util.HashMap;
import java.util.Optional;

/** Использует первое проверенное нападение для доказательства отсутствия второго. */
final class SeriesChecks {
    private final ActionContext context;
    private final HashMap<StrikeAction, ActionEvaluation> first = new HashMap<>();

    SeriesChecks(ActionContext context) {
        this.context = context;
    }

    SeriesAttempt evaluate(SeriesAction action) {
        if (noSecond(action)) {
            return new SeriesAttempt(action, StrikeStatus.IMPOSSIBLE, Optional.empty());
        }
        var evaluation = action.evaluate(context);
        if (evaluation instanceof ActionEvaluation.Available available) {
            return new SeriesAttempt(action, StrikeStatus.AVAILABLE, Optional.of(available.proposal()));
        }
        return new SeriesAttempt(action, StrikeStatus.UNKNOWN, Optional.empty());
    }

    private boolean noSecond(SeriesAction action) {
        var start = new StrikeAction(action.target(), action.waves().getFirst());
        var evaluated = first.computeIfAbsent(start, key -> key.evaluate(context));
        if (!(evaluated instanceof ActionEvaluation.Available available)) {
            return false;
        }
        var second = action.waves().get(1);
        // После победы по этой цели серии уже нет. После неудачи хотя бы один
        // предполагаемый участник второй волны должен выжить и иметь очки для атаки.
        return available.branches().stream().noneMatch(branch -> {
            var position = branch.position();
            return position.board().hostile(action.target(), position.actor()) && second.stream()
                    .map(position.roster()::fighter).flatMap(Optional::stream)
                    .anyMatch(fighter -> fighter.model().remainingMovement() >= MovementAllowance.ACTION_COST);
        });
    }
}
