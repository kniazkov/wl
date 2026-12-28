package com.kniazkov.war.ui.map.vector.water;

/**
 * Относительный целочисленный многогранник макета: десятые логического
 * пикселя, не округлённые заново абсолютные вершины.
 */
record BankPolygon(int x, int y, int ax, int ay, int bx, int by, int cx, int cy, boolean triangle) {
    static BankPolygon create(Point start, Point a, Point b, Point c, boolean triangle) {
        return new BankPolygon(start.x(), start.y(), a.x(), a.y(), b.x(), b.y(), c.x(), c.y(), triangle);
    }

    static Point point(double x, double y) {
        return new Point(tenth(x), tenth(y));
    }

    /** Округлённая мировая или относительная пара десятых. */
    record Point(int x, int y) {
    }

    private static int tenth(double value) {
        return Math.toIntExact(Math.round(value * 10));
    }

    void append(ShoreDetailPath path) {
        path.moveTo(x / 10.0, y / 10.0);
        path.lineTo((x + ax) / 10.0, (y + ay) / 10.0);
        path.lineTo((x + ax + bx) / 10.0, (y + ay + by) / 10.0);
        if (!triangle) {
            path.lineTo((x + ax + bx + cx) / 10.0, (y + ay + by + cy) / 10.0);
        }
        path.close();
    }

    ShorePlan footprint() {
        int endX = x + ax + bx;
        int endY = y + ay + by;
        return new ShorePlan(WaveFootprint.lower(x, x + ax, endX, endX + cx),
                WaveFootprint.lower(y, y + ay, endY, endY + cy),
                WaveFootprint.upper(x, x + ax, endX, endX + cx) + 1,
                WaveFootprint.upper(y, y + ay, endY, endY + cy) + 1);
    }
}
