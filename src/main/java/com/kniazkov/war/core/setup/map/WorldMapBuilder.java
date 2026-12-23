package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Подготовка географии при генерации или загрузке партии. Принадлежит одной задаче.
 * Согласованность дороги, переправы и местности проверяется перед публикацией карты.
 */
public final class WorldMapBuilder {
    private final Grid grid;
    private final byte[] terrain;
    private final boolean[] roads;
    private final boolean[] bridges;
    private final MapObject[] objects;
    private final Map<Cell, Cell> outlets = new HashMap<>();

    /**
     * Создаёт равнину без дорог, мостов и объектов.
     *
     * @param size длина стороны в клетках
     * @throws IllegalArgumentException если размер отличается от 64, 128 и 256
     */
    public WorldMapBuilder(int size) {
        grid = new Grid(size);
        terrain = new byte[grid.area()];
        Arrays.fill(terrain, (byte) Terrain.PLAIN.ordinal());
        roads = new boolean[grid.area()];
        bridges = new boolean[grid.area()];
        objects = new MapObject[grid.area()];
    }

    /**
     * Задаёт исходную местность, сохраняя остальные слои.
     *
     * @param cell клетка карты
     * @param type вид местности
     * @return этот же построитель
     */
    public WorldMapBuilder terrain(Cell cell, Terrain type) {
        terrain[grid.index(cell)] = (byte) type.ordinal();
        return this;
    }

    /**
     * Проводит через клетку дорогу.
     *
     * @param cell клетка карты
     * @return этот же построитель
     */
    public WorldMapBuilder road(Cell cell) {
        roads[grid.index(cell)] = true;
        return this;
    }

    /**
     * Отмечает клетку пролёта моста и проходящую по нему дорогу.
     * Русло реки задаётся в слое местности.
     *
     * @param cell клетка карты
     * @return этот же построитель
     */
    public WorldMapBuilder bridge(Cell cell) {
        int index = grid.index(cell);
        roads[index] = true;
        bridges[index] = true;
        return this;
    }

    /**
     * Занимает все клетки объекта после проверки всего квадрата.
     *
     * @param object описание объекта с координатами его левого верхнего угла
     * @return этот же построитель
     * @throws IndexOutOfBoundsException если объект хотя бы частично выходит за границы карты
     * @throws IllegalArgumentException если клетка уже занята другим объектом
     */
    public WorldMapBuilder place(MapObject object) {
        Cell origin = object.origin();
        int start = grid.index(origin);
        int size = object.type().size();
        grid.index(new Cell(origin.x() + size - 1, origin.y() + size - 1));
        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int index = start + row * grid.size() + column;
                if (objects[index] != null) {
                    throw new IllegalArgumentException("Объекты пересекаются в клетке " + index);
                }
            }
        }
        for (int row = 0; row < size; row++) {
            int offset = start + row * grid.size();
            Arrays.fill(objects, offset, offset + size, object);
        }
        return this;
    }

    /**
     * Указывает одну клетку выбранного генератором водоёма у стен замка.
     * Если к замку примыкает только один водоём, выбор однозначен и этот вызов необязателен.
     *
     * @param origin верхняя левая клетка замка
     * @param water клетка воды в первом кольце, в том числе под мостом
     * @return этот же построитель
     */
    public WorldMapBuilder shipOutlet(Cell origin, Cell water) {
        outlets.put(Objects.requireNonNull(origin, "origin"), Objects.requireNonNull(water, "water"));
        return this;
    }

    /**
     * Публикует независимый снимок. Построитель можно использовать дальше.
     *
     * @return неизменяемая карта
     * @throws IllegalStateException если дорога пересекает объект, горы или воду вне переправы
     *     либо мост расположен вне русла реки, либо неверно указан выход к воде
     */
    public WorldMap build() {
        Terrain[] types = Terrain.values();
        for (int index = 0; index < roads.length; index++) {
            if (roads[index]) {
                checkRoad(index, types[Byte.toUnsignedInt(terrain[index])]);
            }
        }
        return new LayeredWorldMap(grid, terrain, roads, bridges, objects, outlets);
    }

    private void checkRoad(int index, Terrain type) {
        if (objects[index] != null || type == Terrain.MOUNTAINS) {
            throw new IllegalStateException("Препятствие на дороге в клетке " + index);
        }
        if (bridges[index]) {
            if (type != Terrain.RIVER) {
                throw new IllegalStateException("Мост вне русла реки в клетке " + index);
            }
        } else if (type.water()) {
            throw new IllegalStateException("Дорога по воде без моста в клетке " + index);
        }
    }
}
