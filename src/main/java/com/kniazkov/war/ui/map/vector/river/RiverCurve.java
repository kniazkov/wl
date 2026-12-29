package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Кубический изгиб с общими концевыми касательными и ограниченной локальной шириной. */
final class RiverCurve {
    private static final int STEPS = 12;
    // Около 0.58 радиуса поворота четверти окружности: закругление
    // сохраняет исходный центр внутри канала радиуса 9 пикселей.
    private static final double CONTROL = RasterScale.CELL_PIXELS * .29;

    private RiverCurve() {
    }

    static void add(RiverStrokes strokes, RiverPort from, RiverPort to, int owner) {
        var a = from.point();
        var b = to.point();
        var first = RiverTopology.CARDINAL.get(from.direction());
        var last = RiverTopology.CARDINAL.get(to.direction());
        var c = a.shift(-first.dx() * CONTROL, -first.dy() * CONTROL);
        var d = b.shift(-last.dx() * CONTROL, -last.dy() * CONTROL);
        double sway = first.dx() == -last.dx() && first.dy() == -last.dy() ? 2.5 * Math.sin(owner * .73) : 0;
        var previous = a;
        for (int i = 1; i <= STEPS; i++) {
            double t = (double) i / STEPS;
            var next = point(a, c, d, b, t, sway);
            strokes.add(previous, next, false);
            previous = next;
        }
    }

    private static RiverPoint point(RiverPoint a, RiverPoint c, RiverPoint d, RiverPoint b,
                                    double t, double sway) {
        double u = 1 - t;
        double x = basis(a.x(), c.x(), d.x(), b.x(), u, t);
        double y = basis(a.y(), c.y(), d.y(), b.y(), u, t);
        // Лёгкая извилина даже на прямой, с нулевыми значением и
        // производной на обеих общих границах. Не нужна случайность партии.
        double offset = sway * 16 * t * t * u * u / RasterScale.CELL_PIXELS;
        x -= (b.y() - a.y()) * offset;
        y += (b.x() - a.x()) * offset;
        return new RiverPoint(x, y, RiverPorts.NARROW + 2 * t * u);
    }

    private static double basis(double a, double b, double c, double d, double u, double t) {
        return u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d;
    }
}
