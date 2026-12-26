package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import java.util.Set;

/**
 * Условный подход до одного удара выбранным составом.
 * @param position исходная предполагаемая позиция
 * @param origin исходный стек
 * @param members выбранные бойцы
 * @param target вражеский стек или город
 * @param excluded недоступные участники и носители
 */
public record ApproachQuery(PresumedPosition position, Cell origin, Set<FighterRef> members, Cell target,
                            Set<FighterRef> excluded) {
    /** Фиксирует ссылки, не заменяя их действительными номерами соперника. */
    public ApproachQuery {
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }
}
