package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Состояние партии в одной позиции. Доступно ядру, у всех версий одна и та же карта.
 * Переход к следующей позиции сохраняет прежний снимок для независимых расчётов.
 */
public final class WorldState {
    private final WorldMap map;
    private final WorldSnapshot snapshot;

    /**
     * Создаёт позицию до размещения начальных войск. Все руины ещё охраняются.
     *
     * @param map общая карта партии
     * @throws NullPointerException если карта не задана
     */
    public WorldState(WorldMap map) {
        this(map, new WorldSnapshot(GameRules.current(), new UnitId(1), Set.of()));
    }

    private WorldState(WorldMap map, WorldSnapshot snapshot) {
        this.map = Objects.requireNonNull(map, "map");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
    }

    /**
     * Восстанавливает позицию на карте той же партии, сохраняя следующий свободный номер.
     *
     * @param map карта партии
     * @param snapshot сохранённые данные позиции
     * @return восстановленная позиция
     * @throws NullPointerException если отсутствует карта или снимок
     * @throws IndexOutOfBoundsException если координаты руин или храма выходят за границы карты
     * @throws IllegalArgumentException если снимок противоречит карте, правилам или счётчику воинов
     */
    public static WorldState restore(WorldMap map, WorldSnapshot snapshot) {
        WorldState state = new WorldState(map, snapshot);
        for (Cell id : snapshot.takenRuins()) {
            state.objectId(id, MapObject.Type.RUINS);
        }
        snapshot.units().stream().forEach(state::validateUnit);
        return state;
    }

    /**
     * Возвращает общедоступную географию.
     *
     * @return карта партии
     */
    public WorldMap map() {
        return map;
    }

    /**
     * Возвращает правила, закреплённые за партией при её создании.
     *
     * @return версия правил из снимка
     */
    public GameRules rules() {
        return snapshot.rules();
    }

    /**
     * Возвращает данные позиции для сохранения вместе с остальными данными партии.
     *
     * @return неизменяемый снимок
     */
    public WorldSnapshot snapshot() {
        return snapshot;
    }

    /**
     * Выдаёт номер при размещении нового воина. Следующий номер меняется только в новой позиции.
     *
     * @return выданный номер и позиция для дальнейших действий
     * @throws ArithmeticException если следующий свободный номер не помещается в long
     */
    public UnitIdAllocation issueUnitId() {
        return issueUnitId(snapshot.units());
    }

    /**
     * Регистрирует воина и выдаёт ему номер одним переходом после проверки места размещения.
     *
     * @param type тип из каталога партии
     * @return номер нового воина и позиция, в которой его можно найти
     * @throws IllegalArgumentException если тип принадлежит другой версии правил
     * @throws ArithmeticException если следующий свободный номер не помещается в long
     */
    public UnitIdAllocation addUnit(UnitType type) {
        validateType(type);
        return issueUnitId(snapshot.units().add(snapshot.nextUnitId(), type));
    }

    private UnitIdAllocation issueUnitId(UnitRegistry units) {
        UnitId id = snapshot.nextUnitId();
        UnitId next = new UnitId(Math.incrementExact(id.value()));
        WorldSnapshot updated = new WorldSnapshot(rules(), next, snapshot.takenRuins(), units);
        return new UnitIdAllocation(id, new WorldState(map, updated));
    }

    /**
     * Находит воина по номеру в этой позиции. В другой позиции поиск выполняется заново.
     *
     * @param id постоянный номер воина
     * @return состояние воина или пустой результат, если его нет в позиции
     */
    public Optional<Unit> unit(UnitId id) {
        return snapshot.units().find(id);
    }

    /**
     * Записывает рассчитанный остаток очков движения одного воина.
     *
     * @param id номер воина
     * @param points остаток очков движения
     * @return позиция с обновлённым остатком
     * @throws IllegalArgumentException если воина нет в позиции или остаток недопустим
     */
    public WorldState withRemainingMovement(UnitId id, int points) {
        return withUnits(snapshot.units().update(id, unit -> unit.withRemainingMovement(points)));
    }

    /**
     * Учитывает посещение храма одним воином независимо от способа появления на клетке.
     *
     * @param id номер воина
     * @param cell клетка храма
     * @return позиция после благословения
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если воина нет в позиции или на клетке нет храма
     */
    public WorldState withTempleVisited(UnitId id, Cell cell) {
        Cell temple = objectId(cell, MapObject.Type.TEMPLE);
        return withUnits(snapshot.units().update(id, unit -> unit.withTempleVisited(temple)));
    }

    /**
     * Записывает состав бонусов одного рыцаря после операции с его вещами.
     *
     * @param id номер рыцаря
     * @param bonuses полный список его бонусов
     * @return позиция с обновлённым списком
     * @throws IllegalArgumentException если воина нет в позиции или бонусы назначены обычному воину
     */
    public WorldState withBonuses(UnitId id, List<Bonus> bonuses) {
        return withUnits(snapshot.units().update(id, unit -> unit.withBonuses(bonuses)));
    }

    /**
     * Убирает выбывшего воина из реестра, сохраняя следующий свободный номер.
     *
     * @param id номер выбывшего воина
     * @return позиция без этого воина
     * @throws IllegalArgumentException если воина нет в позиции
     */
    public WorldState removeUnit(UnitId id) {
        return withUnits(snapshot.units().without(id));
    }

    private WorldState withUnits(UnitRegistry units) {
        if (snapshot.units() == units) {
            return this;
        }
        return new WorldState(map, new WorldSnapshot(rules(), snapshot.nextUnitId(), snapshot.takenRuins(), units));
    }

    private void validateUnit(Unit unit) {
        if (unit.id().compareTo(snapshot.nextUnitId()) >= 0) {
            throw new IllegalArgumentException("Не выдан номер воина " + unit.id());
        }
        validateType(unit.type());
        for (Cell temple : unit.temples()) {
            objectId(temple, MapObject.Type.TEMPLE);
        }
    }

    private void validateType(UnitType type) {
        if (rules().units().byCode(type.code()) != type) {
            throw new IllegalArgumentException("Тип войск из другой версии правил " + type.code());
        }
    }

    /**
     * Проверяет состояние руин независимо от того, какая сторона их взяла.
     *
     * @param cell клетка руин
     * @return истина, если защитник уже побеждён
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если на клетке нет руин
     */
    public boolean ruinsTaken(Cell cell) {
        return snapshot.takenRuins().contains(objectId(cell, MapObject.Type.RUINS));
    }

    /**
     * Фиксирует победу над защитником. Исходная позиция сохраняется.
     *
     * @param cell клетка взятых руин
     * @return новая позиция после победы
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если на клетке нет руин
     * @throws IllegalStateException если руины уже взяты
     */
    public WorldState withRuinsTaken(Cell cell) {
        Cell id = objectId(cell, MapObject.Type.RUINS);
        if (snapshot.takenRuins().contains(id)) {
            throw new IllegalStateException("Руины уже взяты " + cell);
        }
        Set<Cell> next = new HashSet<>(snapshot.takenRuins());
        next.add(id);
        return new WorldState(map, new WorldSnapshot(rules(), snapshot.nextUnitId(), next, snapshot.units()));
    }

    private Cell objectId(Cell cell, MapObject.Type type) {
        return map.objectAt(cell)
                .filter(object -> object.type() == type)
                .map(MapObject::origin)
                .orElseThrow(() -> new IllegalArgumentException("На клетке " + cell + " нет объекта " + type));
    }
}
