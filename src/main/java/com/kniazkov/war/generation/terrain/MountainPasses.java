package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Открывает узкие проходы от одного подножия до другого, сохраняя толщину обоих склонов. */
final class MountainPasses {
    private static final int SPACING = 6;
    private static final int PEAKS_PER_PASS = 110;

    private final Field field;
    private final boolean[] nearby;

    MountainPasses(Field field) {
        this.field = field;
        nearby = new boolean[field.tiles.length];
    }

    int open(boolean[] pass, int peaks) {
        int removed = 0;
        int left = (peaks + PEAKS_PER_PASS / 2) / PEAKS_PER_PASS;
        for (int tile : field.shuffled(Terrain.MOUNTAINS)) {
            if (left == 0) {
                break;
            }
            int length = cut(tile, 1, field.stride, pass);
            if (length == 0) {
                length = cut(tile, field.stride, 1, pass);
            }
            if (length > 0) {
                removed += length;
                left--;
            }
        }
        return removed;
    }

    private int cut(int tile, int step, int side, boolean[] pass) {
        if (field.tiles[tile - step] != Terrain.PLAIN) {
            return 0;
        }
        int end = tile;
        while (mountain(end)) {
            if (!canRemove(end, step, side)) {
                return 0;
            }
            end += step;
        }
        int length = (end - tile) / step;
        if (length < 3 || length > 5 || field.tiles[end] != Terrain.PLAIN) {
            return 0;
        }
        for (int i = tile; i < end; i += step) {
            field.tiles[i] = Terrain.PLAIN;
            pass[i] = true;
            reserve(i);
        }
        return length;
    }

    private void reserve(int tile) {
        int x = tile % field.stride;
        int y = tile / field.stride;
        for (int row = Math.max(1, y - SPACING); row <= Math.min(y + SPACING, field.size); row++) {
            for (int col = Math.max(1, x - SPACING); col <= Math.min(x + SPACING, field.size); col++) {
                nearby[row * field.stride + col] = true;
            }
        }
    }

    private boolean canRemove(int tile, int step, int side) {
        return !nearby[tile] && supported(tile - side, step, -side) && supported(tile + side, step, side);
    }

    // У каждой клетки, оставшейся на краю прохода, должен быть квадрат 2 × 2 на своём склоне.
    private boolean supported(int tile, int step, int side) {
        return mountain(tile) && mountain(tile + side)
                && (mountain(tile - step) && mountain(tile - step + side)
                || mountain(tile + step) && mountain(tile + step + side));
    }

    private boolean mountain(int tile) {
        return field.tiles[tile] == Terrain.MOUNTAINS;
    }
}
