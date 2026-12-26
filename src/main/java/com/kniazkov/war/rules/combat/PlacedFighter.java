package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;

/**
 * Уцелевший воин и его место после всех последствий боя.
 * @param unit состояние с остатком движения и сохранившимися бонусами
 * @param cell место продолжения
 */
public record PlacedFighter(Unit unit, Cell cell) {
}
