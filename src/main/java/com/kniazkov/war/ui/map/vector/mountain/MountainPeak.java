package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.List;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleSupplier;

/** Параметры центральной вершины, включая передний склон у существующей дороги. */
record MountainPeak(double x, double y, double height, double radius) {
    private static final int CELL = RasterScale.CELL_PIXELS;

    static MountainPeak create(Cell cell, int neighbors, boolean north,
                               DoubleSupplier random, DoubleBinaryOperator roadY) {
        double ht = 29 + random.getAsDouble() * 14 + neighbors * 3.4;
        double rad = 23 + random.getAsDouble() * 5.5 + neighbors * 1.7;
        double x = 18 + cell.x() * CELL + (random.getAsDouble() - 0.5) * 13;
        double y = 28 + cell.y() * CELL + (random.getAsDouble() - 0.5) * 12;
        if (!north) {
            // В исходнике y и предел находятся в сетке с запасом 4px.
            ht = Math.min(ht, y + 4 - cell.y() * CELL + random.getAsDouble() * 8);
            double separation = y - roadY.applyAsDouble(x, y);
            if (separation > 0) {
                double front = Math.clamp(Math.min((73 - separation) / 16, separation / 38), 0, 1);
                y -= 10 * front;
                ht += 12 * front;
                rad += 2 * front;
            }
        }
        return new MountainPeak(x, y, ht, rad);
    }

    void append(DoubleSupplier random, List<MountainCone> cones) {
        cones.add(new MountainCone(x, y, height, radius, (random.getAsDouble() - 0.5) * 1.6));
        for (int k = 0; k < 7; k++) {
            double aa = k * 6.283 / 7 + random.getAsDouble() * 0.33;
            double d = radius * (0.24 + 0.44 * random.getAsDouble());
            double ht = height * (0.91 - d / radius * 0.65 + random.getAsDouble() * 0.13);
            double rad = radius * (0.42 + random.getAsDouble() * 0.25);
            cones.add(new MountainCone(x + Math.cos(aa) * d, y + Math.sin(aa) * d * 0.67, ht, rad, aa));
        }
    }

    MountainCone saddle(MountainPeak other, DoubleSupplier random) {
        double f = 0.32 + random.getAsDouble() * 0.36;
        double cx = x + (other.x - x) * f + (random.getAsDouble() - 0.5) * 10;
        double cy = y + (other.y - y) * f;
        double ht = Math.min(height, other.height) * (0.67 + random.getAsDouble() * 0.23);
        double rad = 23 + random.getAsDouble() * 6;
        return new MountainCone(cx, cy, ht, rad, random.getAsDouble() - 0.5);
    }
}
