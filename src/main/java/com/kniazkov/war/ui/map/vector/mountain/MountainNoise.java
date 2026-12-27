package com.kniazkov.war.ui.map.vector.mountain;

/** Неизменяемая периодическая таблица Float32 и билинейный шум макета. */
public final class MountainNoise {
    private static final int SIDE = 256;
    private static final int MASK = SIDE * SIDE - 1;
    // Мировой шум не зависит от числа понятийных вершин и порядка рутины отрисовки.
    private static final MountainNoise WORLD = new MountainNoise(10271, 0);
    private final float[] table;

    MountainNoise(int seed, int draws) {
        int state = seed;
        for (int i = 0; i < draws; i++) {
            state = next(state);
        }
        table = new float[SIDE * SIDE];
        for (int i = 0; i < table.length; i++) {
            state = next(state);
            table[i] = (float) (Integer.toUnsignedLong(state) / 4294967296.0 * 2 - 1);
        }
    }

    private static int next(int state) {
        return state * 1664525 + 1013904223;
    }

    /** {@return общая неизменяемая таблица шума для реальных миров} */
    public static MountainNoise world() {
        return WORLD;
    }

    /**
     * Билинейный шум в периоде 256, в координатах исходного макета.
     * @param x абсцисса шума
     * @param y ордината шума
     * @return интерполированный отсчёт
     */
    public double value(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            throw new IllegalArgumentException("Неконечная координата шума");
        }
        double i = Math.floor(x);
        double j = Math.floor(y);
        double a = x - i;
        double b = y - j;
        int k = ((int) (i % SIDE) & 255) + (((int) (j % SIDE) & 255) << 8);
        return (table[k] * (1 - a) + table[(k + 1) & MASK] * a) * (1 - b)
                + (table[(k + SIDE) & MASK] * (1 - a) + table[(k + SIDE + 1) & MASK] * a) * b;
    }

    /** {@return примитивная нагрузка общей таблицы, без заголовка Java} */
    public long payloadBytes() {
        return (long) table.length * Float.BYTES;
    }
}
