package com.kniazkov.war.ui.map.vector.water;

import java.awt.geom.Path2D;

/** Один ограниченный составной путь: до двух фигур M/L/L/Z либо M/Q/L/Z на владельца. */
final class ShoreDetailPath {
    private final Path2D.Float path;
    private final int capacity;
    private int segments;
    private int coordinates;

    ShoreDetailPath(int owners) {
        capacity = Math.multiplyExact(8, owners);
        path = new Path2D.Float(Path2D.WIND_NON_ZERO, capacity);
    }

    void reset() {
        path.reset();
        segments = 0;
        coordinates = 0;
    }

    void moveTo(double x, double y) {
        add(2);
        path.moveTo(x, y);
    }

    void lineTo(double x, double y) {
        add(2);
        path.lineTo(x, y);
    }

    void quadTo(double x, double y, double endX, double endY) {
        add(4);
        path.quadTo(x, y, endX, endY);
    }

    void close() {
        add(0);
        path.closePath();
    }

    private void add(int count) {
        if (segments == capacity || coordinates > 2 * capacity - count) {
            throw new IllegalStateException("Превышена ёмкость пути береговых деталей");
        }
        segments++;
        coordinates += count;
    }

    Path2D.Float path() {
        return path;
    }
}
