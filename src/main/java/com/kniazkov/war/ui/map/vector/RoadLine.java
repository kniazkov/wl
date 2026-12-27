package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;

/** Общая геометрия фактического отрезка дороги, без выбора маршрута. */
public interface RoadLine {
    /** {@return первая клетка отрезка} */
    Cell from();

    /** {@return вторая клетка; равна первой у одиночной дорожной клетки} */
    Cell to();
}
