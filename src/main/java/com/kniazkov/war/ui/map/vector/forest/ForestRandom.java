package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.concurrent.CancellationException;

/** Поток только одной мировой клетки/стадии, не использует ни каталог, ни игровой RNG. */
final class ForestRandom {
    private int seed;

    ForestRandom(LandscapeGeometry geometry, Cell owner, int kind, int ordinal) {
        seed = (int) geometry.variation(owner, FigureLayer.FOREST, kind, ordinal);
    }

    double next() {
        seed = seed * 1664525 + 1013904223;
        return Integer.toUnsignedLong(seed) / 4294967296.0;
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Размещение леса отменено");
        }
    }
}
