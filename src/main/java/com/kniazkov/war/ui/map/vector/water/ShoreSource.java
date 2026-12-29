package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.Objects;

/** Прямоугольный источник исходных клеток; игровой адаптер всегда квадратный. */
record ShoreSource(int columns, int rows, TerrainAt source) {
    static final int GUARD = 4;
    private static final int CELL = RasterScale.CELL_PIXELS;

    ShoreSource {
        if (columns < 1 || rows < 1 || columns > 256 || rows > 256) {
            throw new IllegalArgumentException("Недопустимый размер географии берега");
        }
        Objects.requireNonNull(source);
    }

    static ShoreSource of(WaterTopology water) {
        int size = water.geography().size();
        return new ShoreSource(size, size, water::clampedTerrain);
    }

    static ShoreSource of(LandscapeGeometry geography) {
        int size = geography.size();
        return new ShoreSource(size, size, (x, y) -> geography.terrain(new Cell(x, y)));
    }

    Terrain terrain(int x, int y) {
        return source.at(Math.clamp(x, 0, columns - 1), Math.clamp(y, 0, rows - 1));
    }

    int x(int logical) {
        return x(logical, GUARD);
    }

    int y(int logical) {
        return y(logical, GUARD);
    }

    int x(int logical, int guard) {
        return Math.clamp(logical, -guard, columns * CELL + guard);
    }

    int y(int logical, int guard) {
        return Math.clamp(logical, -guard, rows * CELL + guard);
    }

    @FunctionalInterface
    interface TerrainAt {
        Terrain at(int x, int y);
    }
}
