package com.kniazkov.war.ui.map.vector.water;

/** Неизменяемая таблица мирового шума из макета, без игрового генератора. */
public final class ShoreNoise {
    static final int MEMORY = 65536 * Float.BYTES;
    private final float[] table = new float[65536];

    /**
     * Неизменяемая графическая таблица от заданного начального состояния.
     * @param seed начальное состояние
     */
    public ShoreNoise(int seed) {
        for (int index = 0; index < table.length; index++) {
            seed = seed * 1664525 + 1013904223;
            table[index] = (float) (Integer.toUnsignedLong(seed) / 4294967296.0 * 2 - 1);
        }
    }

    /**
     * Сглаженный отсчёт в мировой шкале шума.
     * @param x абсцисса
     * @param y ордината
     * @return интерполированное значение
     */
    public double at(double x, double y) {
        int i = (int) Math.floor(x);
        int j = (int) Math.floor(y);
        double u = x - i;
        double v = y - j;
        int k = (i & 255) + 256 * (j & 255);
        u *= u * (3 - 2 * u);
        v *= v * (3 - 2 * v);
        return (1 - v) * (table[k] * (1 - u) + table[(k + 1) & 65535] * u)
                + v * (table[(k + 256) & 65535] * (1 - u) + table[(k + 257) & 65535] * u);
    }
}
