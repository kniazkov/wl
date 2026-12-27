package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Локальные действительные горные проходы и площадки, упакованные по клеткам мира. */
final class MountainPasses {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final int HALF = CELL / 2;
    private static final int CLEAR = 7;
    private static final int ROCK = 1;
    private static final int WALKABLE = 2;
    private static final int SITE = 4;
    private static final int PASS = 8;
    private final int size;
    private final byte[] flags;

    MountainPasses(LandscapeGeometry geometry) {
        size = geometry.size();
        flags = new byte[size * size];
        for (int y = 0; y < size; y++) {
            MountainRandom.checkpoint();
            for (int x = 0; x < size; x++) {
                var cell = new Cell(x, y);
                var terrain = geometry.terrain(cell);
                int value = terrain == Terrain.MOUNTAINS ? ROCK : 0;
                if (terrain != Terrain.MOUNTAINS && (!terrain.water() || geometry.hasBridge(cell))) {
                    value |= WALKABLE;
                }
                if (geometry.objectAt(cell).isPresent()) {
                    value |= SITE;
                }
                if (geometry.hasBridge(cell)) {
                    value |= PASS;
                }
                flags[y * size + x] = (byte) value;
            }
        }
        markPasses();
    }

    private void markPasses() {
        for (int y = 0; y < size; y++) {
            MountainRandom.checkpoint();
            for (int x = 0; x < size; x++) {
                if (walkable(x, y) && narrow(x, y)) {
                    flags[y * size + x] |= PASS;
                }
            }
        }
    }

    private boolean narrow(int x, int y) {
        // Прямой и диагональные перешейки: проход существует только между реальными скалами.
        return opposite(x, y, 1, 0) || opposite(x, y, 0, 1)
                || opposite(x, y, 1, 1) || opposite(x, y, 1, -1);
    }

    private boolean opposite(int x, int y, int dx, int dy) {
        return rock(x - dx, y - dy) && rock(x + dx, y + dy);
    }

    boolean rock(int x, int y) {
        return has(x, y, ROCK);
    }

    private boolean walkable(int x, int y) {
        return has(x, y, WALKABLE);
    }

    private boolean pass(int x, int y) {
        return has(x, y, PASS);
    }

    private boolean has(int x, int y, int flag) {
        return x >= 0 && x < size && y >= 0 && y < size && (flags[y * size + x] & flag) != 0;
    }

    boolean protectedPoint(int x, int y) {
        int column = Math.floorDiv(x, CELL);
        int row = Math.floorDiv(y, CELL);
        if (has(column, row, SITE)) {
            return true;
        }
        if (!walkable(column, row)) {
            return false;
        }
        // Центральная полоса соединяет центр клетки с центром соседнего настоящего прохода.
        // У входа сохраняется только соединение с горловиной; за пределы суши оно не продолжается.
        int dx = Math.floorMod(x, CELL) - HALF;
        int dy = Math.floorMod(y, CELL) - HALF;
        return pass(column, row) && Math.abs(dx) <= CLEAR && Math.abs(dy) <= CLEAR
                || arm(column, row, dx, dy, 1, 0) || arm(column, row, dx, dy, 0, 1)
                || arm(column, row, dx, dy, -1, 0) || arm(column, row, dx, dy, 0, -1)
                || diagonal(column, row, dx, dy);
    }

    private boolean arm(int x, int y, int dx, int dy, int sx, int sy) {
        int along = dx * sx + dy * sy;
        int across = dx * sy - dy * sx;
        return Math.abs(across) <= CLEAR && along >= -CLEAR
                && walkable(x + sx, y + sy) && (pass(x, y) || pass(x + sx, y + sy));
    }

    private boolean diagonal(int x, int y, int dx, int dy) {
        int sx = dx < 0 ? -1 : 1;
        int sy = dy < 0 ? -1 : 1;
        // Только настоящие диагональные соседи; не рисуем разрез в соседней горной клетке.
        return Math.abs(Math.abs(dx) - Math.abs(dy)) <= CLEAR
                && walkable(x + sx, y + sy) && (pass(x, y) || pass(x + sx, y + sy));
    }

    long payloadBytes() {
        return flags.length;
    }
}
