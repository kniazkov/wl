package com.kniazkov.war.core.newgame;

/** Выбор игрока с учётом доли болот в общей доле воды. */
public enum Geography {
    /** Выбрать один из доступных типов перед первой попыткой. */
    RANDOM(0),
    /** Один основной материк. */
    MAINLAND(0),
    /** От двух до четырёх континентов. */
    CONTINENTS(10),
    /** Архипелаг с замками не менее чем на пяти островах. */
    ARCHIPELAGO(25);

    private final int minimumWater;

    Geography(int minimumWater) {
        this.minimumWater = minimumWater;
    }

    /** {@return наименьшая допустимая доля воды и болот в процентах} */
    public int minimumWater() {
        return minimumWater;
    }

    /**
     * Проверяет доступность варианта при текущих настройках.
     * @param shares доли после перераспределения
     * @return разрешён ли выбор
     */
    public boolean available(TerrainShares shares) {
        return shares.water() >= minimumWater;
    }
}
