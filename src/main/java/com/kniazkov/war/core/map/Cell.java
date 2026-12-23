package com.kniazkov.war.core.map;

import java.util.Comparator;

/**
 * Координаты клетки. Начало отсчёта находится в левом верхнем углу карты.
 * Принадлежность конкретной карте проверяет {@link WorldMap#contains(Cell)}.
 *
 * @param x номер столбца, растёт вправо от нуля
 * @param y номер строки, растёт вниз от нуля
 */
public record Cell(int x, int y) {
    /** Порядок обхода карты по строкам сверху вниз, внутри строки слева направо. */
    public static final Comparator<Cell> ROW_ORDER = Comparator.comparingInt(Cell::y).thenComparingInt(Cell::x);

    /**
     * Вычисляет координаты соседней клетки без проверки границ и проходимости.
     *
     * @param direction направление шага
     * @return новая клетка, которая может оказаться за пределами карты
     * @throws NullPointerException если направление не задано
     */
    public Cell step(Direction direction) {
        return new Cell(x + direction.dx(), y + direction.dy());
    }
}
