package com.kniazkov.war.ui.map.vector.water;

/** Неизменяемое региональное поле сглаженной глубины и трёх весов берегового рельефа. */
public final class ShoreBaseField {
    private final ShorePlan plan;
    private final ShoreBuffer buffer;

    ShoreBaseField(ShorePlan plan, ShoreBuffer buffer) {
        // Буфер заморожен; массивы не выдаются и не копируются.
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return исходный план логических координат результата} */
    public ShorePlan plan() {
        return plan;
    }

    /**
     * Сглаженное знаковое расстояние от границы исходных клеток; положительный знак — водная сторона.
     * Последующее шумовое уточнение и сохранение узких проходов ещё не применены.
     * @param x мировая логическая колонка
     * @param y мировая логическая строка
     * @return знаковое расстояние
     */
    public float distance(int x, int y) {
        return buffer.distance(plan.index(x, y));
    }

    /**
     * Нормированный исходный вес холмов в соседних клетках суши, без сглаживания расстояния.
     * @param x мировая логическая колонка
     * @param y мировая логическая строка
     * @return вес холмов
     */
    public float hill(int x, int y) {
        return buffer.hill(plan.index(x, y));
    }

    /**
     * Нормированный исходный вес гор.
     * @param x мировая логическая колонка
     * @param y мировая логическая строка
     * @return вес скал
     */
    public float stone(int x, int y) {
        return buffer.stone(plan.index(x, y));
    }

    /**
     * Нормированный исходный вес леса.
     * @param x мировая логическая колонка
     * @param y мировая логическая строка
     * @return вес древесной кромки
     */
    public float wood(int x, int y) {
        return buffer.wood(plan.index(x, y));
    }
}
