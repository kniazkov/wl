package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/**
 * Ограниченная прямоугольная область целых логических отсчётов гор.
 * @param left первая колонка
 * @param top первая строка
 * @param right исключённая правая граница
 * @param bottom исключённая нижняя граница
 */
public record MountainFieldPlan(int left, int top, int right, int bottom) {
    // Максимальная сторона, как у исходной блочной проекции: физическое округление,
    // логические концевые узлы и максимальный запас рабочего растра.
    private static final int BLOCK_SIDE = (BlockRasterizer.BLOCK_CELLS + 2 * RasterPadding.MAX_CELLS)
            * RasterScale.CELL_PIXELS + (int) Math.ceil((3 + 2 * RasterPadding.MAX_PIXELS) / RasterScale.MIN_RATIO) + 3;
    /** Дополнительный конечный запас: контакты ±12, градиент и концы проекции, высота скал. */
    public static final int MAX_SIDE = BLOCK_SIDE + 2 * 14 + (int) Math.ceil(MountainField.MAX_HEIGHT) + 4;
    /** Запас исходной абсциссы для деформации до 6.3px и билинейного соседнего отсчёта. */
    public static final int HALO_X = 8;
    /** Запас исходной ординаты для деформации до 4.88px и билинейного соседнего отсчёта. */
    public static final int HALO_Y = 6;

    /** Проверяет размер и возможность расширения до любых выделений. */
    public MountainFieldPlan {
        if (left >= right || top >= bottom || (long) right - left > MAX_SIDE || (long) bottom - top > MAX_SIDE) {
            throw new IllegalArgumentException("Недопустимая область поля гор");
        }
        Math.subtractExact(left, HALO_X);
        Math.subtractExact(top, HALO_Y);
        Math.addExact(right, HALO_X);
        Math.addExact(bottom, HALO_Y);
    }

    /**
     * Строит глобальную целочисленную сетку, включая крайние узлы рабочей области.
     * @param area мировые границы рабочего блока в клетках
     * @return план ограниченного запроса
     */
    public static MountainFieldPlan forArea(WorldBounds area) {
        if (area.empty()) {
            throw new IllegalArgumentException("Пустая область поля гор");
        }
        int cell = RasterScale.CELL_PIXELS;
        return new MountainFieldPlan(Math.toIntExact((long) Math.floor(area.left() * cell)),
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

    /** {@return точная полезная нагрузка выходного Float32 массива} */
    public long resultBytes() {
        return (long) width() * height() * Float.BYTES;
    }

    /** {@return точная нагрузка исходного Float32 массива с запасом} */
    public long baseBytes() {
        return (long) (width() + 2 * HALO_X) * (height() + 2 * HALO_Y) * Float.BYTES;
    }

    int index(int x, int y) {
        if (x < left || x >= right || y < top || y >= bottom) {
            throw new IndexOutOfBoundsException("Отсчёт вне поля гор");
        }
        return (y - top) * width() + x - left;
    }
}
