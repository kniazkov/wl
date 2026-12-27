package com.kniazkov.war.ui.map.vector.contour;

/** Неизменяемый источник конечных скалярных отсчётов в общей мировой сетке. */
@FunctionalInterface
public interface ContourSample {
    /**
     * Читает отсчёт, не меняя поле и не меняя координатную сетку.
     * @param x мировая логическая абсцисса
     * @param y мировая логическая ордината
     * @return конечное скалярное значение
     */
    double value(int x, int y);
}
