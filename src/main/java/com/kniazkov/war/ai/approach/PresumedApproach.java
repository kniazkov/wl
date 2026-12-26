package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.rules.combat.BattleScenario;
import java.util.List;
import java.util.Set;

/**
 * Законный в базовом допущении подход, остановленный перед оплатой и разрешением боя.
 * @param position модель у цели до атаки
 * @param steps проверенные приказы, включая последний ещё не исполненный удар
 * @param carriers использованные носители
 */
public record PresumedApproach(PresumedPosition position, List<ApproachStep> steps, Set<FighterRef> carriers) {
    /** Фиксирует доказательство подхода. */
    public PresumedApproach {
        steps = List.copyOf(steps);
        carriers = Set.copyOf(carriers);
    }

    /** {@return проверенный вход P10, оплата атаки производится только там} */
    public BattleScenario battle() {
        var last = steps.getLast();
        return position.battle(last.from(), last.remaining().keySet(), last.to());
    }
}
