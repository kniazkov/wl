package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемая часть сохранения с данными позиции. География хранится отдельно.
 * Снимок принадлежит ядру и не передаётся игрокам.
 *
 * @param rules правила партии, выбранные по номеру версии
 * @param nextUnitId следующий свободный номер с учётом всех выбывших воинов
 * @param ruins исходные описания руин и отметки об их взятии
 * @param units версии воинов, присутствующих в позиции
 * @param deployment замки, стеки и индексы размещения и владения
 * @param orders действующие задания и их очерёдность
 */
public record WorldSnapshot(GameRules rules, UnitId nextUnitId, RuinsState ruins, UnitRegistry units,
                            Deployment deployment, MovementOrders orders) {
    /**
     * Создаёт снимок по правилам первой версии.
     *
     * @param nextUnitId следующий свободный номер
     * @param ruins описания и состояние руин
     */
    public WorldSnapshot(UnitId nextUnitId, RuinsState ruins) {
        this(GameRules.V1, nextUnitId, ruins);
    }

    /**
     * Создаёт снимок без воинов, сохраняя следующий свободный номер.
     *
     * @param rules правила партии
     * @param nextUnitId следующий свободный номер
     * @param ruins описания и состояние руин
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, RuinsState ruins) {
        this(rules, nextUnitId, ruins, UnitRegistry.EMPTY);
    }

    /**
     * Создаёт снимок до размещения воинов и назначения маршрутов.
     *
     * @param rules правила партии
     * @param nextUnitId следующий свободный номер
     * @param ruins описания и состояние руин
     * @param units реестр воинов
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, RuinsState ruins, UnitRegistry units) {
        this(rules, nextUnitId, ruins, units, Deployment.EMPTY, MovementOrders.EMPTY);
    }

    /**
     * Проверяет наличие всех частей позиции.
     *
     * @throws NullPointerException если отсутствует обязательное значение
     */
    public WorldSnapshot {
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(nextUnitId, "nextUnitId");
        Objects.requireNonNull(ruins, "ruins");
        Objects.requireNonNull(units, "units");
        Objects.requireNonNull(deployment, "deployment");
        Objects.requireNonNull(orders, "orders");
    }

    /** {@return только отметки о взятии для расчёта проходимости} */
    public Set<Cell> takenRuins() {
        return ruins.taken();
    }

    static WorldSnapshot initial(WorldMap map, Map<Cell, CastleState> castles, Map<Cell, RuinsSpec> specs) {
        RuinsState ruins = new RuinsState(specs, Set.of());
        WorldSnapshot snapshot = new WorldSnapshot(GameRules.current(), new UnitId(1), ruins,
                UnitRegistry.EMPTY, Deployment.initial(castles), MovementOrders.EMPTY);
        snapshot.validate(map);
        return snapshot;
    }

    WorldSnapshot afterIssue(UnitRegistry updated) {
        UnitId next = new UnitId(Math.incrementExact(nextUnitId.value()));
        return new WorldSnapshot(rules, next, ruins, updated, deployment, orders);
    }

    WorldSnapshot withRuinsTaken(Cell id) {
        return new WorldSnapshot(rules, nextUnitId, ruins.withTaken(id), units, deployment, orders);
    }

    WorldSnapshot withRemainingMovement(UnitId id, int points) {
        UnitRegistry updated = units.update(id, unit -> unit.withRemainingMovement(points));
        return withUnits(updated, deployment, orders);
    }

    WorldSnapshot withoutUnit(UnitId id) {
        return withUnits(units.without(id), deployment.remove(id), orders.without(Set.of(id)));
    }

    WorldSnapshot reordered(UnitId id, UnitRegistry updated) {
        return units == updated ? this : withUnits(updated, deployment.reorder(id, updated), orders);
    }

    WorldSnapshot withUnits(UnitRegistry updated, Deployment placed, MovementOrders tasks) {
        if (units == updated && deployment == placed && orders == tasks) {
            return this;
        }
        return new WorldSnapshot(rules, nextUnitId, ruins, updated, placed, tasks);
    }

    void validate(WorldMap map) {
        ruins.validate(map, this);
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
