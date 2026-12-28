package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Общие неизменяемые таблицы целочисленных расстояний и исходной функции Гаусса. */
final class ShoreLookup {
    private static final int CELL = RasterScale.CELL_PIXELS;
    static final int RADIUS = 4;
    static final int SIDE = 2 * RADIUS + 1;
    static final int LIMIT = 95 * 95;
    private static final Axis[] AXES = axes();
    private static final double[] EXP = exponential();

    private ShoreLookup() {
    }

    private static Axis[] axes() {
        var result = new Axis[CELL];
        for (int offset = 0; offset < CELL; offset++) {
            result[offset] = new Axis(offset);
        }
        return result;
    }

    private static double[] exponential() {
        // dx,dy — целые логические координаты, строго меньше 95.
        var result = new double[2 * 94 * 94 + 1];
        for (int i = 0; i < result.length; i++) {
            result[i] = Math.exp(-i / 790.0);
        }
        return result;
    }

    static Axis axis(int logical) {
        return AXES[Math.floorMod(logical, CELL)];
    }

    static double weight(int squaredDistance) {
        return EXP[squaredDistance];
    }

    static final class Axis {
        private final int[] centers;
        private final int[] boxes;

        Axis(int offset) {
            centers = new int[SIDE];
            boxes = new int[SIDE];
            for (int i = 0; i < SIDE; i++) {
                int dx = Math.abs(offset - (i - RADIUS) * CELL - CELL / 2);
                centers[i] = dx * dx;
                int gap = Math.max(0, dx - CELL / 2);
                boxes[i] = gap * gap;
            }
        }

        int center(int i) {
            return centers[i];
        }

        int box(int i) {
            return boxes[i];
        }
    }
}
