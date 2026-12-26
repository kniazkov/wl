package com.kniazkov.war.ai.offense;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;

/**
 * Открытая враждебная цель до проверки подхода.
 * @param cell каноническая клетка стека или замка
 * @param owner открытый владелец
 * @param castle является ли цель замком
 * @param required сохранять ли цель вне обычного бюджета P14 при наличии удара
 */
public record OffensiveTarget(Cell cell, Owner owner, boolean castle, boolean required) {
}
