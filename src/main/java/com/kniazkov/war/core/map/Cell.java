package com.kniazkov.war.core.map;

/**
 * Координаты клетки. Начало отсчёта находится в левом верхнем углу карты.
 * Принадлежность конкретной карте проверяет {@link WorldMap#contains(Cell)}.
 *
 * @param x номер столбца, растёт вправо от нуля
 * @param y номер строки, растёт вниз от нуля
 */
public record Cell(int x, int y) {
}
