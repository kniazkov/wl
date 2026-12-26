package com.kniazkov.war.core.view.strength;

/**
 * Сопоставимые составляющие силы P12 в единицах личной силы воина.
 * @param army наступательная сила армии без повторного счёта
 * @param castles ценность владений
 * @param knights дополнительные возможности рыцарей
 */
public record SideScore(double army, double castles, double knights) {
    /** Нулевая сила стороны без владений. */
    public static final SideScore ZERO = new SideScore(0, 0, 0);

    /** Проверяет диапазон сохраняемых оценок. */
    public SideScore {
        if (!valid(army) || !valid(castles) || !valid(knights) || !valid(army + castles + knights)) {
            throw new IllegalArgumentException("Недопустимая оценка силы");
        }
    }

    /** {@return общая сила стороны} */
    public double total() {
        return army + castles + knights;
    }

    private static boolean valid(double value) {
        return Double.isFinite(value) && value >= 0;
    }
}
