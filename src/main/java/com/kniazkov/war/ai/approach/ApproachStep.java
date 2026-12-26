package com.kniazkov.war.ai.approach;

import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.List;
import java.util.Map;

/**
 * Проверенный приказ в условной модели; остатки атаки показывают её цену, а не применённый бой.
 * @param from исходное место
 * @param to цель приказа
 * @param action смысл последнего шага
 * @param path путь обычного приказа
 * @param remaining остатки участников после оплаты
 */
public record ApproachStep(Cell from, Cell to, Action action, List<Cell> path, Map<FighterRef, Integer> remaining) {
    /** Сохраняет путь и остатки неизменяемыми. */
    public ApproachStep {
        path = List.copyOf(path);
        remaining = Map.copyOf(remaining);
    }
}
