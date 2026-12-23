package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bag;
import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Неизменяемая часть сохранения с данными позиции. География хранится отдельно.
 * Снимок принадлежит ядру и не передаётся игрокам.
 *
 * @param rules правила партии, выбранные по номеру версии
 * @param nextUnitId следующий свободный номер с учётом всех выбывших воинов
 * @param ruins исходные описания руин и отметки об их взятии
 * @param units версии воинов, присутствующих в позиции
 * @param deployment замки, стеки и индексы размещения и владения
 * @param orders действующие задания и последние выданные номера приказов каждой стороны
 * @param libraryAccess стороны, чьи рыцари хотя бы раз вошли в библиотеку за эту партию
 * @param bags непустые мешки по клеткам поля и верхним левым клеткам замков
 * @param economies казна и блокировка заказов каждой стороны
 */
public record WorldSnapshot(GameRules rules, UnitId nextUnitId, RuinsState ruins, UnitRegistry units,
                            Deployment deployment, MovementOrders orders, Set<Side> libraryAccess,
                            Map<Cell, Bag> bags, Map<Side, SideEconomy> economies) {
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
     * Создаёт позицию с начальной казной, без мешков, до первого посещения библиотеки.
     *
     * @param rules версия правил партии
     * @param nextUnitId следующий свободный номер
     * @param ruins описания и состояние руин
     * @param units реестр воинов
     * @param deployment размещение войск и владельцы замков
     * @param orders действующие задания
     */
    public WorldSnapshot(GameRules rules, UnitId nextUnitId, RuinsState ruins, UnitRegistry units,
                         Deployment deployment, MovementOrders orders) {
        this(rules, nextUnitId, ruins, units, deployment, orders, Set.of(), Map.of(),
                Accounts.initial(deployment, units));
    }

    /**
     * Проверяет наличие частей позиции и фиксирует коллекции снимка.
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
        libraryAccess = Set.copyOf(libraryAccess);
        bags = Map.copyOf(bags);
        economies = Map.copyOf(economies);
    }

    /** {@return только отметки о взятии для расчёта проходимости} */
    public Set<Cell> takenRuins() {
        return ruins.taken();
    }

    static WorldSnapshot initial(WorldMap map, Map<Cell, CastleState> castles, Map<Cell, RuinsSpec> specs) {
        RuinsState ruins = new RuinsState(specs, Set.of());
        var initial = Map.copyOf(castles);
        Deployment deployment = Deployment.initial(initial);
        WorldSnapshot snapshot = new WorldSnapshot(GameRules.current(), new UnitId(1), ruins,
                UnitRegistry.EMPTY, deployment, MovementOrders.EMPTY, Set.of(),
                BagPlacement.initial(initial), Accounts.initial(deployment, UnitRegistry.EMPTY));
        snapshot.validate(map);
        return snapshot;
    }

    WorldSnapshot afterIssue(UnitRegistry updated) {
        UnitId next = new UnitId(Math.incrementExact(nextUnitId.value()));
        var accounts = updated == units ? economies
                : Accounts.include(economies, updated.find(nextUnitId).orElseThrow().owner());
        return new WorldSnapshot(rules, next, ruins, updated, deployment, orders, libraryAccess, bags, accounts);
    }

    WorldSnapshot withRuinsTaken(Cell id) {
        return new WorldSnapshot(rules, nextUnitId, ruins.withTaken(id), units, deployment, orders,
                libraryAccess, bags, economies);
    }

    WorldSnapshot withCastleOwner(Cell origin, Side side) {
        CastleState captured = deployment.castle(origin).capturedBy(side);
        var next = withUnits(units, deployment.withCastle(origin, captured), orders);
        return next.withEconomies(Accounts.include(economies, side));
    }

    WorldSnapshot withRemainingMovement(UnitId id, int points) {
        UnitRegistry updated = units.update(id, unit -> unit.withRemainingMovement(points));
        return withUnits(updated, deployment, orders);
    }

    WorldSnapshot withoutUnit(UnitId id, WorldMap map, Optional<Cell> site) {
        UnitRegistry remaining = units.without(id);
        var items = units.find(id).orElseThrow().bonuses();
        return new WorldSnapshot(rules, nextUnitId, ruins, remaining, deployment.remove(id),
                orders.without(Set.of(id)), libraryAccess, BagPlacement.afterLoss(map, bags, site, items), economies);
    }

    WorldSnapshot withBags(Map<Cell, Bag> updated) {
        return new WorldSnapshot(rules, nextUnitId, ruins, units, deployment, orders,
                libraryAccess, updated, economies);
    }

    WorldSnapshot withEconomies(Map<Side, SideEconomy> updated) {
        return updated == economies ? this
                : new WorldSnapshot(rules, nextUnitId, ruins, units, deployment, orders, libraryAccess, bags, updated);
    }

    WorldSnapshot updateAndReorder(UnitId id, UnaryOperator<Unit> change) {
        UnitRegistry updated = units.update(id, change);
        return units == updated ? this : withUnits(updated, deployment.reorder(id, updated), orders);
    }

    WorldSnapshot withUnits(UnitRegistry updated, Deployment placed, MovementOrders tasks) {
        if (units == updated && deployment == placed && orders == tasks) {
            return this;
        }
        return new WorldSnapshot(rules, nextUnitId, ruins, updated, placed, tasks, libraryAccess, bags, economies);
    }

    WorldSnapshot afterLibraryVisit(Cell cell) {
        Optional<Side> reader = newReaderAt(cell);
        if (reader.isEmpty()) {
            return this;
        }
        var readers = EnumSet.noneOf(Side.class);
        readers.addAll(libraryAccess);
        readers.add(reader.orElseThrow());
        return new WorldSnapshot(rules, nextUnitId, ruins, units, deployment, orders, readers, bags, economies);
    }

    private Optional<Side> newReaderAt(Cell cell) {
        return knightSideAt(cell).filter(side -> !libraryAccess.contains(side));
    }

    Optional<Side> knightSideAt(Cell cell) {
        var stack = deployment.at(cell);
        if (stack.isEmpty() || !(stack.orElseThrow().owner() instanceof Side side)) {
            return Optional.empty();
        }
        UnitType knight = rules.units().knight();
        for (UnitId id : stack.orElseThrow().members()) {
            if (units.find(id).orElseThrow().type() == knight) {
                return Optional.of(side);
            }
        }
        return Optional.empty();
    }

    void validate(WorldMap map) {
        ruins.validate(map, this);
        units.stream().forEach(unit -> validateUnit(map, unit));
        deployment.validate(map, this);
        orders.validate(map, deployment);
        BagPlacement.validate(map, bags);
        Accounts.validate(this);
        validateLibraries(map);
    }

    private void validateLibraries(WorldMap map) {
        var libraries = map.objects(MapObject.Type.LIBRARY);
        if (libraries.isEmpty() && !libraryAccess.isEmpty()) {
            throw new IllegalArgumentException("Справочник открыт на карте без библиотек");
        }
        for (MapObject library : libraries) {
            if (newReaderAt(library.origin()).isPresent()) {
                throw new IllegalArgumentException("Рыцарь в библиотеке без доступа к справочнику " + library.origin());
            }
        }
    }

    private void validateUnit(WorldMap map, Unit unit) {
        if (unit.id().compareTo(nextUnitId) >= 0) {
            throw new IllegalArgumentException("Не выдан номер воина " + unit.id());
        }
        validateType(unit.type());
        if (unit.owner() instanceof Side side) {
            Accounts.require(this, side);
        }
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
