package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.rules.movement.MovementAllowance;
import java.util.Optional;

/** Один вызов общей модели удара; отсутствие маршрута не становится доказательством. */
final class StrikeChecks {
    private StrikeChecks() {
    }

    static StrikeAttempt evaluate(PresumedPosition position, OffensiveTarget target, OffensiveGroup group) {
        var action = new StrikeAction(target.cell(), group.members());
        // Ни один условный переход текущего хода не восстанавливает очки участника.
        // Каждый выбранный боец обязан оплатить удар даже после поездки на носителе.
        if (group.members().stream().anyMatch(ref -> position.roster().fighter(ref).orElseThrow()
                .model().remainingMovement() < MovementAllowance.ACTION_COST)) {
            return new StrikeAttempt(group, action, StrikeStatus.IMPOSSIBLE, Optional.empty());
        }
        var evaluated = action.evaluate(ActionContext.start(position));
        if (evaluated instanceof ActionEvaluation.Available available) {
            return new StrikeAttempt(group, action, StrikeStatus.AVAILABLE, Optional.of(available.proposal()));
        }
        // Optional.empty от P07/#122 может означать неподтверждённую пересадку,
        // паузу у мешка либо ограничение поиска, а не недостижимость во всех вариантах.
        return new StrikeAttempt(group, action, StrikeStatus.UNKNOWN, Optional.empty());
    }
}
