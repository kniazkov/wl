package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.Objects;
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
     * @throws IndexOutOfBoundsException если координаты руин выходят за границы карты
     * @throws IllegalArgumentException если в снимке как взятая отмечена клетка без руин
     */
    public static WorldState restore(WorldMap map, WorldSnapshot snapshot) {
        WorldState state = new WorldState(map, snapshot);
        for (Cell id : snapshot.takenRuins()) {
            state.ruinsId(id);
        }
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
        UnitId id = snapshot.nextUnitId();
        UnitId next = new UnitId(Math.incrementExact(id.value()));
        WorldSnapshot updated = new WorldSnapshot(rules(), next, snapshot.takenRuins());
        return new UnitIdAllocation(id, new WorldState(map, updated));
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
        return snapshot.takenRuins().contains(ruinsId(cell));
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
        Cell id = ruinsId(cell);
        if (snapshot.takenRuins().contains(id)) {
            throw new IllegalStateException("Руины уже взяты " + cell);
        }
        Set<Cell> next = new HashSet<>(snapshot.takenRuins());
        next.add(id);
        return new WorldState(map, new WorldSnapshot(rules(), snapshot.nextUnitId(), next));
    }

    private Cell ruinsId(Cell cell) {
        return map.objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.RUINS)
                .map(MapObject::origin)
                .orElseThrow(() -> new IllegalArgumentException("На клетке нет руин " + cell));
    }
}
