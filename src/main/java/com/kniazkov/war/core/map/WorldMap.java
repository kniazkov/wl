package com.kniazkov.war.core.map;

import java.util.Optional;

/**
 * Неизменяемая география одной партии, общая для всех сторон и ветвей прогноза.
 * Все запросы свойств клетки за пределами карты приводят к {@link IndexOutOfBoundsException}.
 */
public interface WorldMap {
    /**
     * Возвращает размер квадратной карты.
     *
     * @return длина стороны в клетках
     */
    int size();

    /**
     * Проверяет обе координаты, в том числе при поиске соседей на краю карты.
     *
     * @param cell проверяемая клетка
     * @return истина, если клетка находится на карте
     */
    boolean contains(Cell cell);

    /**
     * Возвращает исходную местность независимо от построек.
     *
     * @param cell клетка карты
     * @return исходная местность
     */
    Terrain terrain(Cell cell);

    /**
     * Проверяет наличие дороги, включая участок на мосту.
     *
     * @param cell клетка карты
     * @return истина, если через клетку проходит дорога
     */
    boolean hasRoad(Cell cell);

    /**
     * Проверяет наличие переправы через реку.
     *
     * @param cell клетка карты
     * @return истина, если клетка занята мостом
     */
    boolean hasBridge(Cell cell);

    /**
     * Находит неподвижный объект по любой занимаемой им клетке.
     *
     * @param cell клетка карты
     * @return описание объекта или пустой результат для свободной клетки
     */
    Optional<MapObject> objectAt(Cell cell);

    /**
     * Обходит кольцо вокруг всей площади объекта от верхнего левого угла против часовой стрелки.
     * Клетки за краем карты пропускаются. Рельеф и занятость клеток на обход не влияют.
     *
     * @param object объект или предполагаемое место его размещения
     * @param distance номер кольца от границы объекта, начиная с единицы
     * @return последовательность клеток с независимым ленивым итератором для каждого обхода
     * @throws IllegalArgumentException если номер кольца меньше единицы
     * @throws IndexOutOfBoundsException если сам объект выходит за границы карты
     */
    default Iterable<Cell> ring(MapObject object, int distance) {
        return new CellRing(this, object, distance);
    }
}
