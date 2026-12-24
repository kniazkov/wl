package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;

/** Выращивает широкие хребты и распределяет холмы между подножиями и перевалами. */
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

    // Лес и русла уже на месте. Теперь можно занять оставшиеся просветы между склонами.
    boolean finishPasses() {
        for (int tile = 0; tile < field.tiles.length; tile++) {
            Terrain type = field.tiles[tile];
            if (type == Terrain.PLAIN || type == Terrain.HILLS || type == Terrain.FOREST) {
                mark(tile, 1, field.stride);
                mark(tile, field.stride, 1);
            }
        }
        int needed = 0;
        for (int tile = 0; tile < pass.length; tile++) {
            if (pass[tile] && field.tiles[tile] == Terrain.PLAIN) {
                field.tiles[tile] = Terrain.HILLS;
                needed++;
            }
        }
        return needed == 0 || release(needed);
    }

    // Учитываем и естественные разрывы. У входов продолжаем полосу только между двумя склонами.
    private void mark(int tile, int side, int along) {
        if (field.tiles[tile - side] == Terrain.MOUNTAINS && field.tiles[tile + side] == Terrain.MOUNTAINS) {
            pass[tile] = true;
            markEntrance(tile - along, side);
            markEntrance(tile + along, side);
        }
    }

    private void markEntrance(int tile, int side) {
        if (slope(tile - side) && slope(tile + side)) {
            pass[tile] = true;
        }
    }

    private boolean slope(int tile) {
        return field.tiles[tile] == Terrain.HILLS || field.tiles[tile] == Terrain.MOUNTAINS;
    }

    // Сохраняем суммарную площадь. В первую очередь переносим холмы с внешних углов хребта.
    private boolean release(int count) {
        int[] hills = field.shuffled(Terrain.HILLS);
        for (int faces = 0; faces <= 1; faces++) {
            for (int tile : hills) {
                if (!pass[tile] && sides(tile) == faces) {
                    field.tiles[tile] = Terrain.PLAIN;
                    if (--count == 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private int sides(int tile) {
        int count = 0;
        for (int step : field.steps) {
            if (field.tiles[tile + step] == Terrain.MOUNTAINS) {
                count++;
            }
        }
        return count;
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
