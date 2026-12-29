package com.kniazkov.war.ui.map.vector.river;

/** Перспективная проекция: видимая ширина зависит от оси. */
final class RiverPerspectiveProjection {
    private final double x;
    private final double y;
    private RiverChannelPoint best = RiverChannelPoint.EMPTY;

    RiverPerspectiveProjection(double x, double y) {
        this.x = x;
        this.y = y;
    }

    void consider(float[] segments, int offset, float from, float to) {
        double ax = segments[offset];
        double ay = segments[offset + 1];
        double vx = segments[offset + 2] - ax;
        double vy = segments[offset + 3] - ay;
        double length = Math.hypot(vx, vy);
        double dx = length == 0 ? 1 : vx / length;
        double dy = length == 0 ? 0 : vy / length;
        // Исходный JS проецирует на отрезок, а не бесконечную ось.
        double s = Math.clamp((x - ax) * dx + (y - ay) * dy, 0, length);
        double u = x - ax - s * dx;
        double v = y - ay - s * dy;
        double t = length == 0 ? 0 : s / length;
        double radius = segments[offset + 4] + t * ((double) segments[offset + 5] - segments[offset + 4]);
        double signed = radius * width(dy) - Math.hypot(u, v);
        // Объединение реальных рукавов сохраняет широкий приток.
        if (signed > best.distance()) {
            best = selected(signed, Math.min(from + s, to + length - s), dx, dy, u, v);
        }
    }

    private static RiverChannelPoint selected(double signed, double travel, double dx, double dy, double u, double v) {
        double sign = dx < 0 || dx == 0 && dy < 0 ? -1 : 1;
        double tx = dx == 0 ? 0 : sign * dx;
        double ty = dy == 0 ? 0 : sign * dy;
        return new RiverChannelPoint(signed, travel, tx * v - ty * u, tx, ty);
    }

    static double width(double dy) {
        return .78 + .22 * Math.abs(dy);
    }

    RiverChannelPoint point() {
        return best;
    }
}
