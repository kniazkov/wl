package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.geom.Path2D;

/** Переиспользуемая геометрия одного штриха: четыре вершины в мировых единицах. */
final class GrassBlade {
    private static final double PIXEL = 1.0 / RasterScale.CELL_PIXELS;
    private final double[] x = new double[4];
    private final double[] y = new double[4];

    void set(MeadowRandom random, GrassBand band, double cx, double cy, double theta) {
        x[0] = cx + random.between(-5, 6) * PIXEL;
        y[0] = cy + random.between(-4, 4) * PIXEL;
        double angle = theta + random.between(-1.05, 1.05);
        double length = random.between(0.65, 2.85) * band.length() * PIXEL;
        double u = length * Math.cos(angle);
        double v = length * Math.sin(angle);
        double b = random.between(0.17, 0.50);
        // Четырёхугольник повторяет направленный штрих макета, а не круглую точку.
        x[1] = x[0] + 0.48 * u - v * b;
        y[1] = y[0] + 0.48 * v + u * b;
        x[2] = x[0] + u;
        y[2] = y[0] + v;
        x[3] = x[2] - 0.58 * u + v * b * 0.64;
        y[3] = y[2] - 0.58 * v - u * b * 0.64;
    }

    boolean allowed(LandscapeGeometry geometry, WorldBounds area) {
        double left = minimum(x);
        double right = maximum(x);
        double top = minimum(y);
        double bottom = maximum(y);
        if (right <= area.left() || left >= area.right() || bottom <= area.top() || top >= area.bottom()) {
            return false;
        }
        // Проверяем полные габариты, а не только исходную клетку или кончик травинки.
        for (int row = (int) Math.floor(top); row <= (int) Math.floor(bottom); row++) {
            for (int column = (int) Math.floor(left); column <= (int) Math.floor(right); column++) {
                if (!geometry.surfaceCell(column, row)) {
                    return false;
                }
            }
        }
        return true;
    }

    boolean dry(GroundRoots roots) {
        return roots.dry(x[0], y[0]);
    }

    void append(Path2D path) {
        path.moveTo(x[0], y[0]);
        for (int i = 1; i < x.length; i++) {
            path.lineTo(x[i], y[i]);
        }
        path.closePath();
    }

    private static double minimum(double[] values) {
        return Math.min(Math.min(values[0], values[1]), Math.min(values[2], values[3]));
    }

    private static double maximum(double[] values) {
        return Math.max(Math.max(values[0], values[1]), Math.max(values[2], values[3]));
    }
}
