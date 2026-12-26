package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import java.math.BigDecimal;
import java.util.Set;

/**
 * Непосредственная ветвь одного переисполненного действия.
 * @param position расстановка после действия
 * @param probability точная условная вероятность
 * @param reserved фактически задействованные в этой ветви бойцы и носители
 * @param cash доказанный расход и поступление
 */
public record ActionBranch(PresumedPosition position, BigDecimal probability, Set<FighterRef> reserved,
                           CashEffect cash) {
    /** Сохраняет ресурсы и проверяет положительную массу. */
    public ActionBranch {
        reserved = Set.copyOf(reserved);
        probability = probability.stripTrailingZeros();
        if (probability.signum() <= 0 || probability.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Недопустимая условная вероятность");
        }
    }
}
