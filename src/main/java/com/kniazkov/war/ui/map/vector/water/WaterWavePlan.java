package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;

/**
 * Ограниченный запрос ряби с дополнительными отсчётами для целых фигур.
 * @param visible логическая область рабочего изображения
 */
public record WaterWavePlan(ShorePlan visible) {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int HALO = 24;
    // Максимальный выступ пары гребней <15, плюс четыре пикселя AA.
    private static final int CREST_REACH = 20;
    // У группы максимум 7+5.45 по x, плюс AA; все дочерние
    // центры в радиусе ещё 7 и помещаются в поле ±24.
    private static final int CLUSTER_REACH = 17;

    /** Проверяет полный запас до вычисления полей. */
    public WaterWavePlan {
        expanded(visible);
    }

    /** {@return ограниченная область поля стороны берега с полным запасом} */
    public ShorePlan field() {
        return expanded(visible);
    }

    private static ShorePlan expanded(ShorePlan plan) {
        return new ShorePlan(Math.subtractExact(plan.left(), HALO), Math.subtractExact(plan.top(), HALO),
                Math.addExact(plan.right(), HALO), Math.addExact(plan.bottom(), HALO));
    }

    /**
     * Консервативная проверка достижения видимой области целой фигурой.
     * @param x центр испытания
     * @param y центр испытания
     * @param cluster группа бликов
     * @return возможно ли пересечение
     */
    public boolean near(double x, double y, boolean cluster) {
        int reach = cluster ? CLUSTER_REACH : CREST_REACH;
        return x >= visible.left() - (double) reach && x <= visible.right() - 1.0 + reach
                && y >= visible.top() - (double) reach && y <= visible.bottom() - 1.0 + reach;
    }

    WaveOwners owners(ShoreSource source) {
        return owners(source.columns(), source.rows());
    }

    /**
     * Общая схема уникальных клеток-владельцев для моря и русла.
     * @param columns число колонок карты
     * @param rows число строк карты
     * @return ограниченная область владельцев
     */
    public WaveOwners owners(int columns, int rows) {
        return new WaveOwners(lower(visible.left(), columns), lower(visible.top(), rows),
                upper(visible.right(), columns), upper(visible.bottom(), rows));
    }

    private static int lower(int coordinate, int size) {
        return Math.clamp(Math.floorDiv(coordinate - CREST_REACH, CELL), 0, size);
    }

    private static int upper(int coordinate, int size) {
        return Math.clamp(Math.floorDiv(coordinate + CREST_REACH, CELL) + 1, 0, size);
    }

    /**
     * Верхняя граница пяти полей и пути одного цвета; временные поля blur
     * больше не нужны в фазе заполнения пути.
     * @return консервативный рабочий резерв, без внешних растров
     */
    public long scratchBytes() {
        var expanded = field();
        long owners = (long) upperCount(visible.width()) * upperCount(visible.height());
        long path = owners * 52 * 36L;
        long fields = 20L * expanded.width() * expanded.height();
        return Math.max(Shoreline.scratchBytes(expanded), Math.addExact(fields, path));
    }

    private static int upperCount(int size) {
        return (size + 2 * CREST_REACH + CELL - 1) / CELL + 1;
    }
}
