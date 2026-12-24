package com.kniazkov.war.core.newgame;

import java.util.Objects;

/**
 * Настройки географии одной партии. На малом поле скрытые настройки плотности не участвуют.
 * @param size размер карты
 * @param geography выбранный режим
 * @param shares точные доли до построения
 * @param castles плотность замков
 * @param ruins плотность руин
 */
public record MapOptions(Size size, Geography geography, TerrainShares shares, Density castles, Density ruins) {
    /** Начальные значения при каждом входе из главного меню. */
    public static final MapOptions DEFAULT = new MapOptions(Size.MEDIUM, Geography.RANDOM,
            TerrainShares.DEFAULT, Density.MEDIUM, Density.MEDIUM);

    /** Размер квадратной карты. */
    public enum Size {
        /** 64 на 64. */
        SMALL(64),
        /** 128 на 128. */
        MEDIUM(128),
        /** 256 на 256. */
        LARGE(256);

        private final int length;

        Size(int length) {
            this.length = length;
        }

        /** {@return длина стороны в клетках} */
        public int length() {
            return length;
        }

        /** {@return число клеток на карте} */
        public int area() {
            return length * length;
        }
    }

    /** Независимая настройка числа объектов каждого вида. */
    public enum Density {
        /** Один объект на норму площади суши. */
        LOW(1),
        /** Два объекта. */
        MEDIUM(2),
        /** Три объекта. */
        HIGH(3);

        private final int factor;

        Density(int factor) {
            this.factor = factor;
        }

        /** {@return множитель нормы} */
        public int factor() {
            return factor;
        }
    }

    /** Проверяет совместимость настроек, исключает влияние скрытых регуляторов. */
    public MapOptions {
        Objects.requireNonNull(size);
        Objects.requireNonNull(castles);
        Objects.requireNonNull(ruins);
        if (!geography.available(shares)) {
            throw new IllegalArgumentException("Недостаточно воды для выбранной географии");
        }
        if (size == Size.SMALL) {
            castles = Density.MEDIUM;
            ruins = Density.MEDIUM;
        }
    }
}
