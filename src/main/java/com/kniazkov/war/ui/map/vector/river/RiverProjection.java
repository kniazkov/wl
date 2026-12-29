package com.kniazkov.war.ui.map.vector.river;

/** Поиск наибольшего вклада канала и его осевой касательной. */
final class RiverProjection {
    static final double FAR = 64;
    private final double x;
    private final double y;
    private double distance = -FAR;
    private double cross;
    private double dx = 1;
    private double dy;

    RiverProjection(double x, double y) {
        this.x = x;
        this.y = y;
    }

    void consider(float[] segments, int offset) {
        double ax = segments[offset];
        double ay = segments[offset + 1];
        double vx = segments[offset + 2] - ax;
        double vy = segments[offset + 3] - ay;
        double squared = vx * vx + vy * vy;
        double t = squared == 0 ? 0 : Math.clamp(((x - ax) * vx + (y - ay) * vy) / squared, 0, 1);
        double u = x - ax - t * vx;
        double v = y - ay - t * vy;
        double radius = segments[offset + 4] + t * (segments[offset + 5] - segments[offset + 4]);
        double signed = radius - Math.hypot(u, v);
        if (signed > distance) {
            distance = signed;
            tangent(vx, vy, squared);
            cross = dx * v - dy * u;
        }
    }

    private void tangent(double vx, double vy, double squared) {
        if (squared == 0) {
            dx = 1;
            dy = 0;
        } else {
            // Смена порядка концов не меняет поперечную систему координат.
            double sign = vx < 0 || vx == 0 && vy < 0 ? -1 : 1;
            double norm = Math.sqrt(squared);
            dx = sign * vx / norm;
            dy = sign * vy / norm;
        }
    }

    RiverSample sample(double boundary) {
        return new RiverSample(Math.min(distance, boundary), cross, dx, dy);
    }
}
