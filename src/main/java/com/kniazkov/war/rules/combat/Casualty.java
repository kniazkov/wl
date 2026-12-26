package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;

/**
 * Погибший воин с остатком его бонусов на момент смерти.
 * @param unit погибший
 * @param cell место потери, в том числе для выпадающих вещей
 */
public record Casualty(Unit unit, Cell cell) {
}
