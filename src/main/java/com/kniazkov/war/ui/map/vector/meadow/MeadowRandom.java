package com.kniazkov.war.ui.map.vector.meadow;

/** Локальная последовательность макета, не связанная с игровыми генераторами. */
final class MeadowRandom {
    private int state;

    MeadowRandom(long seed) {
        state = (int) (seed ^ seed >>> 32);
    }

    double next() {
        // Тот же шаг 32-битного LCG, что в утверждённом HTML, с намеренным переполнением.
        state = state * 1664525 + 1013904223;
        return Integer.toUnsignedLong(state) / 4294967296.0;
    }

    double between(double min, double max) {
        return min + (max - min) * next();
    }

    int pick(int count) {
        return (int) (next() * count);
    }
}
