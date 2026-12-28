package com.kniazkov.war.ui.map.vector.forest;

import java.awt.geom.Path2D;

/** Построитель одного локального пути с округлением координат как в исходном SVG. */
final class TreePath {
    private final Path2D.Double path = new Path2D.Double();
    private double x;
    private double y;

    TreePath move(double px, double py) {
        return moveExact(round(px), round(py));
    }

    TreePath moveExact(double px, double py) {
        x = px;
        y = py;
        path.moveTo(x, y);
        return this;
    }

    TreePath line(double px, double py) {
        return exact(round(px), round(py));
    }

    TreePath relative(double dx, double dy) {
        // В исходном SVG округляется само относительное смещение, не сумма координат.
        return exact(x + round(dx), y + round(dy));
    }

    TreePath exact(double px, double py) {
        x = px;
        y = py;
        path.lineTo(x, y);
        return this;
    }

    TreePath close() {
        path.closePath();
        return this;
    }

    Path2D.Double snapshot() {
        return (Path2D.Double) path.clone();
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
