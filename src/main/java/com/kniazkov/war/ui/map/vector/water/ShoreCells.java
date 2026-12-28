package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Компактный неизменяемый клеточный индекс исходной стороны и изолированных клеток. */
final class ShoreCells {
    static final int CELL = RasterScale.CELL_PIXELS;
    static final int HALF = CELL / 2;
    private static final int WATER = 1;
    private static final int RIVER = 2;
    private static final int ISOLATED = 4;
    private final ShoreSource source;
    private final byte[] cells;

    ShoreCells(ShoreSource source) {
        this.source = source;
        cells = new byte[source.columns() * source.rows()];
        for (int y = 0; y < source.rows(); y++) {
            WaterTopology.checkpoint();
            for (int x = 0; x < source.columns(); x++) {
                cells[y * source.columns() + x] = flags(x, y);
            }
        }
    }

    private byte flags(int x, int y) {
        Terrain terrain = source.terrain(x, y);
        boolean wet = terrain == Terrain.WATER;
        boolean isolated = wet != (source.terrain(x - 1, y) == Terrain.WATER)
                && wet != (source.terrain(x + 1, y) == Terrain.WATER)
                && wet != (source.terrain(x, y - 1) == Terrain.WATER)
                && wet != (source.terrain(x, y + 1) == Terrain.WATER);
        return (byte) ((wet ? WATER : 0) | (terrain == Terrain.RIVER ? RIVER : 0) | (isolated ? ISOLATED : 0));
    }

    int sign(int x, int y) {
        return (flagsAt(x, y) & WATER) != 0 ? 1 : -1;
    }

    boolean river(int x, int y) {
        return (flagsAt(x, y) & RIVER) != 0;
    }

    boolean isolated(int x, int y) {
        return x >= 0 && x < source.columns() && y >= 0 && y < source.rows()
                && (cells[y * source.columns() + x] & ISOLATED) != 0;
    }

    int columns() {
        return source.columns();
    }

    int rows() {
        return source.rows();
    }

    private int flagsAt(int x, int y) {
        int col = Math.clamp(x, 0, source.columns() - 1);
        int row = Math.clamp(y, 0, source.rows() - 1);
        return cells[row * source.columns() + col];
    }
}
