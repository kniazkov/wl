package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/**
 * Ограниченная область целых мировых логических отсчётов берега.
 * @param left первая колонка
 * @param top первая строка
 * @param right исключённая правая граница
 * @param bottom исключённая нижняя граница
 */
public record ShorePlan(int left, int top, int right, int bottom) {
    /** Сумма трёх радиусов по каждой оси; исходная область расширяется только на этот запас. */
    public static final int BLUR_HALO = 14 + 11 + 9;
    /** Обычный максимальный блок плюс запас для локальных деталей и градиентных отсчётов. */
    public static final int MAX_SIDE = (BlockRasterizer.BLOCK_CELLS + 2 * RasterPadding.MAX_CELLS)
            * RasterScale.CELL_PIXELS + (int) Math.ceil((3 + 2 * RasterPadding.MAX_PIXELS) / RasterScale.MIN_RATIO)
            + 3 + 48;

    /** Проверяет размеры до вычисления или выделения массивов. */
    public ShorePlan {
        if (left >= right || top >= bottom || (long) right - left > MAX_SIDE || (long) bottom - top > MAX_SIDE) {
            throw new IllegalArgumentException("Недопустимая область поля берега");
        }
    }

    /**
     * Строит глобальную логическую сетку, включая крайние узлы рабочего блока.
     * @param area мировая область в клеточных единицах
     * @return ограниченный запрос
     */
    public static ShorePlan forArea(WorldBounds area) {
        if (area.empty()) {
            throw new IllegalArgumentException("Пустая область поля берега");
        }
        int cell = RasterScale.CELL_PIXELS;
        return new ShorePlan(Math.toIntExact((long) Math.floor(area.left() * cell)),
                Math.toIntExact((long) Math.floor(area.top() * cell)),
                Math.addExact(Math.toIntExact((long) Math.ceil(area.right() * cell)), 1),
                Math.addExact(Math.toIntExact((long) Math.ceil(area.bottom() * cell)), 1));
    }

    /** {@return число колонок результата} */
    public int width() {
        return right - left;
    }

    /** {@return число строк результата} */
    public int height() {
        return bottom - top;
    }

    /** {@return объём четырёх выходных Float32 массивов} */
    public long resultBytes() {
        return 4L * Float.BYTES * width() * height();
    }

    /**
     * Верхняя граница полезной нагрузки одновременно живых массивов.
     * В фазе сглаживания существуют два расширенных поля и обрезанный результат;
     * в фазе весов — только четыре выходных поля. Сохранённые таблицы неизменяемы.
     * @return консервативный рабочий резерв без внешних изображений растеризатора
     */
    public long scratchBytes() {
        long expanded = (long) (width() + 2 * BLUR_HALO) * (height() + 2 * BLUR_HALO) * Float.BYTES;
        long blur = 2 * expanded + resultBytes() / 4;
        return Math.addExact(Math.max(blur, resultBytes()), ShoreSampler.MEMORY);
    }

    int index(int x, int y) {
        if (x < left || x >= right || y < top || y >= bottom) {
            throw new IndexOutOfBoundsException("Отсчёт вне области поля берега");
        }
        return (y - top) * width() + x - left;
    }
}
