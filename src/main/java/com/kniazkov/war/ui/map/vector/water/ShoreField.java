package com.kniazkov.war.ui.map.vector.water;

/** Неизменяемый региональный снимок итогового расстояния и исходных весов берега. */
public final class ShoreField {
    private final ShoreBaseField base;
    private final ShoreFieldBuffer buffer;

    ShoreField(ShoreBaseField base, ShoreFieldBuffer buffer) {
        this.base = base;
        this.buffer = buffer;
    }

    /** {@return область отсчётов в мировых логических пикселях} */
    public ShorePlan plan() {
        return base.plan();
    }

    /** {@return исходное сглаженное поле и веса, без шумовой и топологической поправки} */
    public ShoreBaseField base() {
        return base;
    }

    /**
     * Положительное значение — открытая вода либо защищённый вход в устье,
     * отрицательное — остальная поверхность, ноль — сама граница.
     * @param x мировая логическая колонка
     * @param y мировая логическая строка
     * @return итоговое знаковое расстояние
     */
    public float distance(int x, int y) {
        return buffer.distance(plan().index(x, y));
    }

    /**
     * Выбирает ближайший целый глобальный отсчёт, как land.shore в макете.
     * Рабочий запрос должен включать нужный отсчёт; край блока не подменяет край мира.
     * @param x мировая логическая координата
     * @param y мировая логическая координата
     * @return итоговое знаковое расстояние
     */
    public float distance(double x, double y) {
        return distance(nearest(x), nearest(y));
    }

    /**
     * Единый предикат водной поверхности для будущих корней, берегов и рек.
     * Нулевая граница не считается внутренностью воды.
     * @param x мировая логическая координата
     * @param y мировая логическая координата
     * @return сторона поля
     */
    public Side side(double x, double y) {
        float value = distance(x, y);
        return value > 0 ? Side.WATER : value < 0 ? Side.LAND : Side.EDGE;
    }

    private static int nearest(double coordinate) {
        if (!Double.isFinite(coordinate)) {
            throw new IllegalArgumentException("Нечисловая координата берега");
        }
        return Math.toIntExact(Math.round(coordinate));
    }

    /** Знак исключительно графического поля, не игровой тип клетки или проходимость. */
    public enum Side {
        /** Сухая сторона. */
        LAND,
        /** Нулевая граница. */
        EDGE,
        /** Водная сторона. */
        WATER
    }
}
