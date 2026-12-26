package com.kniazkov.war.ai.series;

import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.List;
import java.util.Set;

/**
 * Один упорядоченный вариант серии одного хода; разные порядки сравниваются отдельно.
 * @param position исходная предполагаемая позиция
 * @param target одна общая цель
 * @param waves последовательность назначенных составов, для каждой ветви уточняемых по уцелевшим
 * @param excluded недоступные воины и носители
 */
public record SeriesQuery(PresumedPosition position, Cell target, List<Set<FighterRef>> waves,
                          Set<FighterRef> excluded) {
    /** Фиксирует конечное расписание, не восстанавливая очки между попытками. */
    public SeriesQuery {
        waves = waves.stream().map(Set::copyOf).toList();
        excluded = Set.copyOf(excluded);
        if (waves.size() < 2 || waves.stream().anyMatch(wave -> wave.isEmpty()
                || wave.size() > UnitStack.FIELD_LIMIT)) {
            throw new IllegalArgumentException("Для серии нужны хотя бы два допустимых состава");
        }
    }
}
