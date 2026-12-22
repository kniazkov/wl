package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемая часть сохранения с данными позиции. География хранится отдельно.
 * Снимок принадлежит ядру и не передаётся игрокам.
 *
 * @param rules правила партии, выбранные по номеру версии
 * @param nextUnitId следующий свободный номер с учётом всех выбывших воинов
 * @param takenRuins идентификаторы взятых руин
 * @param units версии воинов, присутствующих в позиции
 * @param deployment стеки и обратный индекс мест воинов
 * @param orders действующие задания и их очерёдность
 */
public record WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins, UnitRegistry units,
                            Deployment deployment, MovementOrders orders) {
    /**
     * Создаёт снимок по правилам первой версии.
     *
     * @param nextUnitId следующий свободный номер
     * @param takenRuins идентификаторы взятых руин
     */
    public WorldSnapshot(UnitId nextUnitId, Set<Cell> takenRuins) {
        this(GameRules.V1, nextUnitId, takenRuins);
    }

    /**
     * Создаёт снимок без воинов, сохраняя следующий свободный номер.
     *
     * @param rules правила партии
     * @param nextUnitId следующий свободный номер
     * @param takenRuins идентификаторы взятых руин
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins) {
        this(rules, nextUnitId, takenRuins, UnitRegistry.EMPTY);
    }

    /**
     * Создаёт снимок до размещения воинов и назначения маршрутов.
     *
     * @param rules правила партии
     * @param nextUnitId следующий свободный номер
     * @param takenRuins идентификаторы взятых руин
     * @param units реестр воинов
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, Set<Cell> takenRuins, UnitRegistry units) {
        this(rules, nextUnitId, takenRuins, units, Deployment.EMPTY, MovementOrders.EMPTY);
    }

    /**
     * Фиксирует данные позиции независимо от дальнейших изменений исходной коллекции.
     *
     * @throws NullPointerException если отсутствует обязательное значение или элемент множества руин
     */
    public WorldSnapshot {
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(nextUnitId, "nextUnitId");
        takenRuins = Set.copyOf(takenRuins);
        Objects.requireNonNull(units, "units");
        Objects.requireNonNull(deployment, "deployment");
        Objects.requireNonNull(orders, "orders");
    }

    void validate(WorldMap map) {
        for (Cell id : takenRuins) {
            objectId(map, id, MapObject.Type.RUINS);
        }
        units.stream().forEach(unit -> validateUnit(map, unit));
        deployment.validate(map, this);
        orders.validate(map, deployment);
    }

    private void validateUnit(WorldMap map, Unit unit) {
        if (unit.id().compareTo(nextUnitId) >= 0) {
            throw new IllegalArgumentException("Не выдан номер воина " + unit.id());
        }
        validateType(unit.type());
        for (Cell temple : unit.temples()) {
            objectId(map, temple, MapObject.Type.TEMPLE);
        }
    }

    void validateType(UnitType type) {
        if (rules.units().byCode(type.code()) != type) {
            throw new IllegalArgumentException("Тип войск из другой версии правил " + type.code());
        }
    }

    static Cell objectId(WorldMap map, Cell cell, MapObject.Type type) {
        return map.objectAt(cell)
                .filter(object -> object.type() == type)
                .map(MapObject::origin)
                .orElseThrow(() -> new IllegalArgumentException("На клетке " + cell + " нет объекта " + type));
    }
}
