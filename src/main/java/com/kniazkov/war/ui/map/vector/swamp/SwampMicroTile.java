package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.ShoreDetailMask;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import java.awt.geom.AffineTransform;

/** Канонический восьмиклеточный квадрат, независимый от видимого края запроса. */
record SwampMicroTile(int column, int row) {
    static final int CELLS = 8;
    static final int PIXELS = CELLS * 36;
    private static final int FIELD_HALO = 48;
    private static final int OWNERS = (CELLS + 2) * (CELLS + 2);

    ShorePlan core() {
        return new ShorePlan(column * PIXELS, row * PIXELS, (column + 1) * PIXELS + 1, (row + 1) * PIXELS + 1);
    }

    ShorePlan field() {
        var c = core();
        // Соседний владелец может начать в -2 или +38 px; ещё до 5.8 px
        // до конца блика. 48 px хватает для полного отсчёта и округления.
        return new ShorePlan(c.left() - FIELD_HALO, c.top() - FIELD_HALO,
                c.right() + FIELD_HALO, c.bottom() + FIELD_HALO);
    }

    DeviceBounds bounds(AffineTransform transform) {
        int left = x(column * PIXELS, transform);
        int top = y(row * PIXELS, transform);
        int right = x((column + 1) * PIXELS, transform);
        int bottom = y((row + 1) * PIXELS, transform);
        return new DeviceBounds(left, top, right, bottom);
    }

    private static int x(int p, AffineTransform t) {
        return Math.toIntExact(Math.round(p * t.getScaleX() + t.getTranslateX()));
    }

    private static int y(int p, AffineTransform t) {
        return Math.toIntExact(Math.round(p * t.getScaleY() + t.getTranslateY()));
    }

    static int owners() {
        return OWNERS;
    }

    static long scratchBytes() {
        var field = new SwampMicroTile(0, 0).field();
        long data = SwampField.bytes(field);
        long preparation = SwampNeighborhood.bytes(field) + Shoreline.scratchBytes(field);
        // Максимальный физический масштаб игрового растра 2. Маска одного
        // полного канонического квадрата, затем другой цветовой набор.
        long side = 2L * PIXELS + 2;
        long painting = SwampMicroPaths.bytes(OWNERS) + ShoreDetailMask.scratchBytes(side, side);
        return data + Math.max(preparation, painting);
    }
}
