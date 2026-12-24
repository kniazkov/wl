package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Выращивает широкие хребты с перевалами и восстанавливает предгорья после прокладки рек. */
final class Highlands {
    private final Field field;
    private final boolean[] pass;

    Highlands(Field field) {
        this.field = field;
        pass = new boolean[field.tiles.length];
    }

    boolean grow(TerrainBudget budget, int percent) {
        int length = (field.size * percent + 25) / 50;
        int target = budget.highlands() - budget.hills();
        var ridges = new Ridges(field, budget);
        int peaks = ridges.grow(length);
        if (peaks < target || peaks >= budget.highlands()) {
            return false;
        }
        peaks -= new MountainPasses(field).open(pass, peaks);
        return foothills(budget.highlands() - peaks);
    }

    boolean foothills(int count) {
        if (count == 0) {
            return true;
        }
        int[] positions = field.shuffled(Terrain.PLAIN);
        // Сначала заполняем подножия вдоль склонов, затем соединяем их на поворотах.
        for (int[] steps : new int[][] {field.steps, field.neighbors}) {
            for (int tile : positions) {
                if (!pass[tile] && field.tiles[tile] == Terrain.PLAIN && adjacent(tile, steps)) {
                    field.tiles[tile] = Terrain.HILLS;
                    if (--count == 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean adjacent(int tile, int[] steps) {
        for (int step : steps) {
            if (field.tiles[tile + step] == Terrain.MOUNTAINS) {
                return true;
            }
        }
        return false;
    }
}
