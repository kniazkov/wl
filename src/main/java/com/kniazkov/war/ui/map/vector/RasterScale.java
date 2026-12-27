package com.kniazkov.war.ui.map.vector;

import java.awt.Graphics2D;

/**
 * Фактические физические пиксели на единицу разметки карты, уже с учётом ОС.
 * @param x горизонтальный коэффициент
 * @param y вертикальный коэффициент
 */
public record RasterScale(double x, double y) {
    /** Сторона клетки в единицах игровой разметки, не физических пикселях. */
    public static final int CELL_PIXELS = 36;
    // Даже при предельном уменьшении и максимальном запасе рабочая область
    // меньше минимального мира из 64 клеток; меньший масштаб требует резервного фона.
    /** Минимальное поддержанное физическое масштабирование. */
    public static final double MIN_RATIO = 0.25;
    private static final double MAX = 2.000000001;

    /** Ограничивает размер буфера; небольшой допуск учитывает точность умножения масштаба ОС на ratio. */
    public RasterScale {
        if (!Double.isFinite(x) || !Double.isFinite(y) || x < MIN_RATIO || y < MIN_RATIO || x > MAX || y > MAX) {
            throw new IllegalArgumentException("Недопустимый физический масштаб карты");
        }
    }

    /**
     * Берёт итоговое преобразование пера после масштабирования GamePanel, без повторного умножения.
     * @param pen перо мировой разметки с камерой или без неё
     * @return масштаб растеризации; сдвиг камеры не входит в ключ блока
     */
    public static RasterScale from(Graphics2D pen) {
        var transform = pen.getTransform();
        if (transform.getShearX() != 0 || transform.getShearY() != 0
                || !Double.isFinite(transform.getTranslateX()) || !Double.isFinite(transform.getTranslateY())) {
            throw new IllegalArgumentException("Нужно прямое масштабирование карты");
        }
        return new RasterScale(transform.getScaleX(), transform.getScaleY());
    }

    /** {@return физическая ширина одной клетки} */
    public double cellWidth() {
        return CELL_PIXELS * x;
    }

    /** {@return физическая высота одной клетки} */
    public double cellHeight() {
        return CELL_PIXELS * y;
    }

    /**
     * Округляет общую мировую границу, а не длину отдельного блока.
     * @param cell номер границы столбца в мире
     * @return координата в сетке физических пикселей мира
     */
    public int edgeX(int cell) {
        return Math.toIntExact(Math.round(cell * cellWidth()));
    }

    /**
     * Округляет общую мировую границу строки.
     * @param cell номер границы строки в мире
     * @return координата в сетке физических пикселей мира
     */
    public int edgeY(int cell) {
        return Math.toIntExact(Math.round(cell * cellHeight()));
    }
}
