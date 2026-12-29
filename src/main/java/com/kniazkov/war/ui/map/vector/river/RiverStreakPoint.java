package com.kniazkov.war.ui.map.vector.river;

/** Отсчёт оси с исходным радиусом и направленной касательной. */
record RiverStreakPoint(double x, double y, double radius, double dx, double dy) {
    RiverStreakPoint offset(double value) {
        return new RiverStreakPoint(x - dy * value, y + dx * value, radius, dx, dy);
    }
}
