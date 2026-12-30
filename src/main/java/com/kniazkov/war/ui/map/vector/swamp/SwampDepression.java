package com.kniazkov.war.ui.map.vector.swamp;

/** Одна неровная мелкая впадина; координаты включают исходный четырёхпиксельный guard. */
record SwampDepression(double x, double y, double width, double height, double slant) {
    double value(double xx, double yy) {
        double u = xx - x;
        double v = yy - y + u * slant;
        if (Math.abs(u) > 23 || Math.abs(v) > 14) {
            return -1;
        }
        double a = u / width;
        double b = v / height;
        return 1 - a * a - b * b;
    }
}
