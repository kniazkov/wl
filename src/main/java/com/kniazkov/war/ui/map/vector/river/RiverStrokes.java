package com.kniazkov.war.ui.map.vector.river;

import java.util.Arrays;

/** Упакованные отрезки с радиусами в концах; без пиксельных массивов на весь мир. */
final class RiverStrokes {
    static final int STRIDE = 7;
    // У одиночного изгиба 12 хорд и два выхода; у пары до шести
    // внешних связей, их выходы и короткая соединительная опора.
    static final int MAX_SEGMENTS = 16;
    private final float[] values = new float[STRIDE * MAX_SEGMENTS];
    private int count;

    void add(RiverPoint a, RiverPoint b, boolean mouth) {
        if (count == MAX_SEGMENTS) {
            throw new IllegalStateException("Слишком много хорд в секции русла");
        }
        int offset = STRIDE * count++;
        values[offset] = (float) a.x();
        values[offset + 1] = (float) a.y();
        values[offset + 2] = (float) b.x();
        values[offset + 3] = (float) b.y();
        values[offset + 4] = (float) a.radius();
        values[offset + 5] = (float) b.radius();
        values[offset + 6] = mouth ? 1 : 0;
    }

    float[] finish() {
        return Arrays.copyOf(values, count * STRIDE);
    }
}
