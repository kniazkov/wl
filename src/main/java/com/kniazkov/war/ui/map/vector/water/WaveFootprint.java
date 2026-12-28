package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Полный выпуклый охват гребня, включая управляющую точку и запас AA. */
record WaveFootprint(int left, int top, int right, int bottom) {
    // При минимальном 1/4 один физический пиксель занимает 4 логических.
    private static final int AA = (int) Math.ceil(1 / RasterScale.MIN_RATIO);
    private static final int CELL = RasterScale.CELL_PIXELS;

    static int lower(int a, int b, int c, int d) {
        return Math.floorDiv(Math.min(Math.min(a, b), Math.min(c, d)), 10) - AA;
    }

    static int upper(int a, int b, int c, int d) {
        return Math.floorDiv(Math.max(Math.max(a, b), Math.max(c, d)) + 9, 10) + AA;
    }

    boolean intersects(ShorePlan visible) {
        return left < visible.right() && right >= visible.left()
                && top < visible.bottom() && bottom >= visible.top();
    }

    boolean wet(ShoreField field, ShoreSource source) {
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                if (field.distance(x, y) <= 0
                        || source.terrain(Math.floorDiv(x, CELL), Math.floorDiv(y, CELL)) == Terrain.RIVER) {
                    return false;
                }
            }
        }
        return true;
    }
}
