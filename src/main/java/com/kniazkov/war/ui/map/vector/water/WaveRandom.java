package com.kniazkov.war.ui.map.vector.water;

/** Независимый 32-битный LCG исходного макета; к игровому RNG доступа нет. */
final class WaveRandom {
    private int state;

    WaveRandom(int seed) {
        state = seed;
    }

    static WaveRandom forTrial(long seed, int column, int row, int ordinal) {
        // Смешение включает отдельный номер испытания, поэтому видимость
        // одной фигуры не сдвигает последовательность соседнего центра.
        long hash = seed ^ 0x9e3779b97f4a7c15L * (column + 1);
        hash ^= 0xc2b2ae3d27d4eb4fL * (row + 1);
        hash ^= 0x165667b19e3779f9L * (ordinal + 1);
        hash ^= hash >>> 30;
        hash *= 0xbf58476d1ce4e5b9L;
        hash ^= hash >>> 27;
        hash *= 0x94d049bb133111ebL;
        hash ^= hash >>> 31;
        return new WaveRandom((int) (hash ^ hash >>> 32));
    }

    double next() {
        state = state * 1664525 + 1013904223;
        return Integer.toUnsignedLong(state) / 4294967296.0;
    }
}
