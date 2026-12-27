package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/**
 * План ограниченной выборки глобальной логической сетки (один отсчёт на логический пиксель).
 * @param left первая колонка отсчётов
 * @param top первая строка отсчётов
 * @param right исключённая правая граница отсчётов
 * @param bottom исключённая нижняя граница отсчётов
 * @param verticalMargin доказанный запас исходных строк ниже выборки
 */
public record HillProjectionPlan(int left, int top, int right, int bottom, int verticalMargin) {
    /**
     * Максимальная сторона при самом большом допустимом запасе и минимальном масштабе.
     * Ещё три физических пикселя учитывают округление ширины и обоих запасов;
     * три логических — округление сетки наружу и включение последнего узла.
     */
    public static final int MAX_SIDE = (BlockRasterizer.BLOCK_CELLS + 2 * RasterPadding.MAX_CELLS)
            * RasterScale.CELL_PIXELS + (int) Math.ceil((3 + 2 * RasterPadding.MAX_PIXELS) / RasterScale.MIN_RATIO) + 3;

    /** Проверяет границы до любых выделений. */
    public HillProjectionPlan {
        if (left >= right || top >= bottom || (long) right - left > MAX_SIDE
                || (long) bottom - top > MAX_SIDE || verticalMargin < 2) {
            throw new IllegalArgumentException("Недопустимая область проекции холмов");
        }
        // Нужны градиентные соседи и дополнительная строка для коррекции ближней тени.
        Math.subtractExact(left, 1);
        Math.addExact(right, 1);
        Math.subtractExact(top, 3);
        Math.addExact(Math.addExact(bottom, verticalMargin), 1);
        Math.addExact(Math.addExact(bottom - top, verticalMargin), 5);
    }

    static HillProjectionPlan forArea(WorldBounds area, int margin) {
        int cell = RasterScale.CELL_PIXELS;
        return new HillProjectionPlan(roundDown(area.left() * cell), roundDown(area.top() * cell),
                Math.addExact(roundUp(area.right() * cell), 1), Math.addExact(roundUp(area.bottom() * cell), 1),
                margin);
    }

    private static int roundDown(double coordinate) {
        return Math.toIntExact((long) Math.floor(coordinate));
    }

    private static int roundUp(double coordinate) {
        return Math.toIntExact((long) Math.ceil(coordinate));
    }

    /** {@return число колонок узлов} */
    public int width() {
        return right - left;
    }

    /** {@return число строк узлов} */
    public int height() {
        return bottom - top;
    }

    int start() {
        return bottom + verticalMargin;
    }

    int sourceTop() {
        return top - 3;
    }

    int sourceLength() {
        return height() + verticalMargin + 5;
    }

    /** {@return точный объём двух выходных массивов (float свет, double исходная ордината)} */
    public long resultBytes() {
        return (long) width() * height() * (Float.BYTES + Double.BYTES);
    }

    /** {@return точный суммарный рабочий объём, включая три временные колонки высот float} */
    public long pixelBytes() {
        return Math.addExact(resultBytes(), 3L * Float.BYTES * sourceLength());
    }

    int index(int x, int y) {
        if (x < left || x >= right || y < top || y >= bottom) {
            throw new IndexOutOfBoundsException("Узел вне области проекции");
        }
        return (y - top) * width() + x - left;
    }
}
