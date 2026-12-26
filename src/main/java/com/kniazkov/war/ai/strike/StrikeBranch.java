package com.kniazkov.war.ai.strike;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.rules.combat.BattleOutcome;
import java.util.Set;

/**
 * Непосредственный условный исход одного удара, а не наблюдение за настоящим боем.
 * @param position новая расстановка, включая модельные остатки и сохранённую степень знания
 * @param battle точный исход P10 на локальных номерах этой модели
 * @param lost исходные ссылки всех выбывших, включая расформированные вне боя войска
 * @param value вероятность, материальные последствия, итог партии
 */
public record StrikeBranch(PresumedPosition position, BattleOutcome battle, Set<FighterRef> lost,
                           ResponseOutcome value) {
    /** Фиксирует потери; остальные ссылки исходной модели сохраняются в position. */
    public StrikeBranch {
        lost = Set.copyOf(lost);
    }
}
