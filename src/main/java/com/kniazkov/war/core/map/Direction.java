package com.kniazkov.war.core.map;

/**
 * Восемь направлений шага по квадратной сетке.
 * Столбцы нумеруются слева направо, строки — сверху вниз.
 */
public enum Direction {
    /** Северо-запад. */
    NORTH_WEST(-1, -1),
    /** Север. */
    NORTH(0, -1),
    /** Северо-восток. */
    NORTH_EAST(1, -1),
    /** Восток. */
    EAST(1, 0),
    /** Юго-восток. */
    SOUTH_EAST(1, 1),
    /** Юг. */
    SOUTH(0, 1),
    /** Юго-запад. */
    SOUTH_WEST(-1, 1),
    /** Запад. */
    WEST(-1, 0);

    private final int dx;
    private final int dy;

    Direction(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /**
     * Возвращает горизонтальное смещение за один шаг.
     *
     * @return изменение номера столбца
     */
    public int dx() {
        return dx;
    }

    /**
     * Возвращает вертикальное смещение за один шаг.
     *
     * @return изменение номера строки
     */
    public int dy() {
        return dy;
    }
}
