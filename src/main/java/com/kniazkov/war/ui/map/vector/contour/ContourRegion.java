package com.kniazkov.war.ui.map.vector.contour;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;

/**
 * Ограниченная глобальная логическая сетка для одной системы изолиний.
 * @param left первая мировая колонка
 * @param top первая мировая строка
 * @param width число колонок
 * @param height число строк
 */
public record ContourRegion(int left, int top, int width, int height) {
    /** Верх стороны допустимого рабочего блока, включая запас горных контактов. */
    public static final int MAX_SIDE = (BlockRasterizer.BLOCK_CELLS + 2 * RasterPadding.MAX_CELLS)
            * RasterScale.CELL_PIXELS + (int) Math.ceil((3 + 2 * RasterPadding.MAX_PIXELS) / RasterScale.MIN_RATIO)
            + 3 + 32;

    /** Проверяет размеры и координаты до любой работы с массивами. */
    public ContourRegion {
        if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
            throw new IllegalArgumentException("Недопустимая область изолинии");
        }
        Math.addExact(left, width - 1);
        Math.addExact(top, height - 1);
    }

    int edgeCapacity() {
        return Math.multiplyExact(2, Math.multiplyExact(width, height));
    }
}
