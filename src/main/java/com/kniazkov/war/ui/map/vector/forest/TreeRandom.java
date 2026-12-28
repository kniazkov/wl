package com.kniazkov.war.ui.map.vector.forest;

/** Независимый 32-битный генератор исходной галереи, без игровой случайности. */
final class TreeRandom {
    private int seed = 832721;

    double next() {
        // Переполнение int воспроизводит Math.imul и unsigned >>> 0 в макете.
        seed = seed * 1664525 + 1013904223;
        return Integer.toUnsignedLong(seed) / 4294967296.0;
    }
}
