package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.List;

/** Проверка опоры оставшихся воинов после потери транспорта или бонуса полёта. */
public enum StackSupport {
    /** Общая проверка для всех позиций и вариантов расчёта. */
    INSTANCE;

    /**
     * Находит воинов, которые больше не могут оставаться на клетке. Без общего полёта
     * уцелевший летающий спутник может подхватить только единственного рыцаря.
     *
     * @param map география партии
     * @param types типы войск этой версии правил
     * @param cell клетка оставшегося стека
     * @param remaining все воины этого стека после потери
     * @return погибающие воины в порядке строя
     */
    public List<Unit> unsupported(WorldMap map, UnitCatalog types, Cell cell, List<Unit> remaining) {
        if (map.hasGround(cell) || remaining.isEmpty()) {
            return List.of();
        }
        if (map.waterway(cell) && remaining.stream().anyMatch(unit -> unit.type() == types.ship())) {
            return List.of();
        }
        if (remaining.stream().anyMatch(unit -> unit.bonuses().contains(Bonus.FLIGHT))) {
            return List.of();
        }
        boolean carried = remaining.stream().filter(unit -> unit.type() == types.knight()).count() == 1
                && remaining.stream().anyMatch(unit -> unit.type().canFly());
        return remaining.stream()
                .filter(unit -> !unit.type().canFly())
                .filter(unit -> !carried || unit.type() != types.knight())
                .toList();
    }
}
