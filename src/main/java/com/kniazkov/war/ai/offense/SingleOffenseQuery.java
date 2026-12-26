package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.projection.PresumedPosition;

/**
 * Один ход отвечающего цвета для перечисления одиночных ударов.
 * @param position открытая предполагаемая расстановка
 * @param budget квоты проверок
 */
public record SingleOffenseQuery(PresumedPosition position, OffensiveBudget budget) {
}
