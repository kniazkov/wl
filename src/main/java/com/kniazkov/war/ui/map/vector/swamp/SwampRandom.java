package com.kniazkov.war.ui.map.vector.swamp;

/** Независимый 32-битный генератор исходного макета, не источник случайности партии. */
final class SwampRandom {
    private int seed;

    SwampRandom(int seed) {
        this.seed = seed;
    }

    long state() {
        return Integer.toUnsignedLong(seed);
    }

    double next() {
        seed = seed * 1664525 + 1013904223;
        return Integer.toUnsignedLong(seed) / 4294967296.0;
    }
}
