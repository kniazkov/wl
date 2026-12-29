package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/** Выпуклый охват всех вершин, в том числе контрольной точки и физического AA. */
record RiverWaveBounds(int left, int top, int right, int bottom) {
    private static final int AA = (int) Math.ceil(1 / RasterScale.MIN_RATIO);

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
}
