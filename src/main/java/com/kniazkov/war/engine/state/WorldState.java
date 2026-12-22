package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Состояние партии в одной позиции. Доступно ядру, у всех версий одна и та же карта.
 * При взятии руин меняется только множество взятых руин.
 */
public final class WorldState {
    private final WorldMap map;
    private final Set<Cell> takenRuins;

    /**
     * Создаёт начальную позицию, в которой все руины ещё охраняются.
     *
     * @param map общая карта партии
     * @throws NullPointerException если карта не задана
     */
    public WorldState(WorldMap map) {
        this(Objects.requireNonNull(map, "map"), Set.of());
    }

    private WorldState(WorldMap map, Set<Cell> takenRuins) {
        this.map = map;
        this.takenRuins = Set.copyOf(takenRuins);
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
     * Проверяет состояние руин независимо от того, какая сторона их взяла.
     *
     * @param cell клетка руин
     * @return истина, если защитник уже побеждён
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если на клетке нет руин
     */
    public boolean ruinsTaken(Cell cell) {
        return takenRuins.contains(ruinsId(cell));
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
        if (takenRuins.contains(id)) {
            throw new IllegalStateException("Руины уже взяты " + cell);
        }
        Set<Cell> next = new HashSet<>(takenRuins);
        next.add(id);
        return new WorldState(map, next);
    }

    private Cell ruinsId(Cell cell) {
        return map.objectAt(cell)
                .filter(object -> object.type() == MapObject.Type.RUINS)
                .map(MapObject::origin)
                .orElseThrow(() -> new IllegalArgumentException("На клетке нет руин " + cell));
    }
}
