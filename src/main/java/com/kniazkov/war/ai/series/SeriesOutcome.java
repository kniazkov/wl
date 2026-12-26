package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.ResponseOutcome;
import java.util.Set;

/**
 * Суммарная масса равных конечных расстановок; полные пути сохранены в дереве серии.
 * @param position итоговое условное положение
 * @param value вероятность и изменение активов относительно начала всей серии
 * @param reasons все причины остановки, ведущие к этой расстановке
 */
public record SeriesOutcome(PresumedPosition position, ResponseOutcome value,
                            Set<SeriesNode.StopReason> reasons) {
    /** Фиксирует причины остановки без повторного начисления массы. */
    public SeriesOutcome {
        reasons = Set.copyOf(reasons);
    }
}
