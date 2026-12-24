package com.kniazkov.war.core.newgame;

/**
 * Доли всей карты до разделения воды и болот, гор и холмов. Измеряются в процентах.
 * @param plains равнины
 * @param water открытая вода, реки и болота
 * @param mountains горы и холмы
 * @param forests леса
 */
public record TerrainShares(int plains, int water, int mountains, int forests) {
    /** Исходное положение четырёх регуляторов. */
    public static final TerrainShares DEFAULT = new TerrainShares(50, 25, 10, 15);
    /** Шаг изменения в процентных пунктах. */
    public static final int STEP = 5;

    /** Порядок обхода регуляторов и разрешения равных остатков при округлении. */
    public enum Group {
        /** Равнины. */
        PLAINS(30, 100),
        /** Вода с болотами. */
        WATER(0, 50),
        /** Горы с холмами. */
        MOUNTAINS(0, 25),
        /** Лес. */
        FORESTS(0, 25);

        private final int minimum;
        private final int maximum;

        Group(int minimum, int maximum) {
            this.minimum = minimum;
            this.maximum = maximum;
        }

        /** {@return нижнее положение регулятора в процентах} */
        public int minimum() {
            return minimum;
        }

        /** {@return верхнее положение регулятора в процентах} */
        public int maximum() {
            return maximum;
        }

        private boolean allows(int value) {
            return value >= minimum && value <= maximum && value % STEP == 0;
        }
    }

    /** Проверяет границы, кратность шагу и сумму долей. */
    public TerrainShares {
        if (!Group.PLAINS.allows(plains) || !Group.WATER.allows(water)
                || !Group.MOUNTAINS.allows(mountains) || !Group.FORESTS.allows(forests)
                || plains + water + mountains + forests != 100) {
            throw new IllegalArgumentException("Недопустимые доли местности");
        }
    }

    /**
     * Читает положение одного регулятора.
     * @param group группа местности
     * @return процент от всей площади
     */
    public int share(Group group) {
        return switch (group) {
            case PLAINS -> plains;
            case WATER -> water;
            case MOUNTAINS -> mountains;
            case FORESTS -> forests;
        };
    }

    /**
     * Пересчитывает остальные доли по кругу, начиная с равнин. Каждый шаг меняет ровно две доли.
     * @param selected изменяемый параметр
     * @param target новое значение в процентах
     * @return новые доли относительно этого исходного положения
     * @throws IllegalArgumentException если значение недопустимо
     */
    public TerrainShares adjust(Group selected, int target) {
        if (!selected.allows(target)) {
            throw new IllegalArgumentException("Недопустимое положение регулятора");
        }
        int[] values = {plains, water, mountains, forests};
        int delta = Integer.compare(target, share(selected)) * STEP;
        Group[] order = Group.values();
        int cursor = 0;
        while (values[selected.ordinal()] != target) {
            Group other = order[cursor++ % order.length];
            int next = values[other.ordinal()] - delta;
            if (other != selected && other.allows(next)) {
                values[other.ordinal()] = next;
                values[selected.ordinal()] += delta;
            }
        }
        return new TerrainShares(values[0], values[1], values[2], values[3]);
    }
}
