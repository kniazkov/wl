package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.projection.PresumedPosition;

/**
 * Поиск одиночных и серийных ударов с независимыми квотами.
 * @param position предполагаемая позиция одного хода
 * @param singles квоты одиночных ударов
 * @param series квоты проверок серий
 */
public record OffenseQuery(PresumedPosition position, OffensiveBudget singles, OffensiveBudget series) {
}
