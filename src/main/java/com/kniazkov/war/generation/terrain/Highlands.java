package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Хребты со сменой направления, разрывами и примыкающими к склонам холмами. */
final class Highlands {
    private final Field field;

    Highlands(Field field) {
        this.field = field;
    }

    void grow(TerrainBudget budget, int percent) {
        int length = (field.size * percent + 25) / 50;
        int peaks = budget.highlands() - budget.hills();
        for (int origin : field.shuffled(Terrain.PLAIN)) {
            if (peaks == 0) {
                break;
            }
            if (field.tiles[origin] == Terrain.PLAIN) {
                peaks -= ridge(origin, Math.min(peaks, length));
            }
        }
        foothills(budget.hills());
    }

    void foothills(int count) {
        if (count == 0) {
            return;
        }
        int[] positions = field.shuffled(Terrain.PLAIN);
        for (int position : positions) {
            if (field.beside(position, Terrain.MOUNTAINS)) {
                field.tiles[position] = Terrain.HILLS;
                if (--count == 0) {
                    return;
                }
            }
        }
        for (int position : positions) {
            if (field.tiles[position] == Terrain.PLAIN) {
                field.tiles[position] = Terrain.MOUNTAINS;
                if (--count == 0) {
                    return;
                }
            }
        }
    }

    private int ridge(int position, int length) {
        int direction = field.random.nextInt(field.steps.length);
        int peaks = 0;
        for (int part = 0; part < length && field.tiles[position] == Terrain.PLAIN; part++) {
            if (part == 0 || field.random.nextInt(9) != 0) {
                field.tiles[position] = Terrain.MOUNTAINS;
                peaks++;
            }
            if (field.random.nextInt(5) == 0) {
                direction = (direction + (field.random.nextBoolean() ? 1 : 3)) % 4;
            }
            position += field.steps[direction];
        }
        return peaks;
    }
}
