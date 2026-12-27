package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Мягкий край из slopes: центр равнины остаётся свободным, свет на краю постепенно гаснет. */
final class HillFade {
    private static final int CELL = RasterScale.CELL_PIXELS;

    private HillFade() {
    }

    static double factor(HillField field, int x, int y) {
        int i = Math.floorDiv(x, CELL);
        int j = Math.floorDiv(y, CELL);
        if (field.hill(i, j) && Math.max(Math.abs(x - i * (double) CELL - 18),
                Math.abs(y - j * (double) CELL - 18)) < 14) {
            return 1;
        }
        double distance = 1024;
        for (int v = j - 1; v <= j + 1; v++) {
            for (int u = i - 1; u <= i + 1; u++) {
                if (field.hill(u, v)) {
                    distance = Math.min(distance, squareDistance(x, y, u, v));
                }
            }
        }
        double f = Math.clamp((Math.sqrt(distance) - 7) / 15, 0, 1);
        return 1 - f * f * (3 - 2 * f);
    }

    private static double squareDistance(int x, int y, int i, int j) {
        double dx = Math.max(0, Math.abs(x - i * (double) CELL - 18) - 7);
        double dy = Math.max(0, Math.abs(y - j * (double) CELL - 18) - 7);
        return dx * dx + dy * dy;
    }
}
