package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Terrain;
import java.util.ArrayList;
import java.util.List;

/** Размещает болота у воды, отмечает лесные перевалы и выращивает рощи. */
final class Vegetation {
    private final Field field;

    Vegetation(Field field) {
        this.field = field;
    }

    boolean swamps(int count) {
        if (count == 0) {
            return true;
        }
        int[] positions = field.shuffled(Terrain.PLAIN);
        var fringe = new Frontier(field, Terrain.PLAIN);
        for (int origin : positions) {
            int position = origin;
            while (position >= 0) {
                if (field.tiles[position] == Terrain.PLAIN && nearWater(position)) {
                    field.tiles[position] = Terrain.SWAMP;
                    if (--count == 0) {
                        return true;
                    }
                    fringe.extend(position);
                }
                position = fringe.take();
            }
        }
        return widen(positions, count);
    }

    // Если болоту нет места, расширяем водоём, перенося полосу болот вглубь суши.
    private boolean widen(int[] positions, int count) {
        for (int position : positions) {
            if (field.tiles[position] == Terrain.PLAIN) {
                for (int step : field.neighbors) {
                    if (field.tiles[position + step] == Terrain.SWAMP) {
                        field.tiles[position + step] = Terrain.WATER;
                        field.tiles[position] = Terrain.SWAMP;
                        if (--count == 0) {
                            return true;
                        }
                        break;
                    }
                }
            }
        }
        return false;
    }

    List<ForestPass> forests(int count, int percent) {
        if (count == 0) {
            return List.of();
        }
        int[] positions = field.shuffled(Terrain.PLAIN);
        var candidates = new ArrayList<ForestPass>();
        for (int position : positions) {
            int across = crossing(position);
            if (across != 0) {
                candidates.add(new ForestPass(field.cell(position),
                        field.cell(position - across), field.cell(position + across)));
            }
        }
        int chosen = Math.min(count, (candidates.size() * percent + 25) / 50);
        List<ForestPass> passes = List.copyOf(candidates.subList(0, chosen));
        for (ForestPass pass : passes) {
            field.tiles[field.position(pass.center())] = Terrain.FOREST;
        }
        groves(positions, count - chosen);
        return passes;
    }

    private void groves(int[] positions, int count) {
        var edge = new Frontier(field, Terrain.PLAIN);
        int origins = Math.max(1, count / 64);
        int index = 0;
        for (int planted = 0; planted < count; planted++) {
            int position = planted < origins ? -1 : edge.take();
            if (position < 0) {
                while (field.tiles[positions[index]] != Terrain.PLAIN) {
                    index++;
                }
                position = positions[index++];
            }
            field.tiles[position] = Terrain.FOREST;
            edge.extend(position);
        }
    }

    private boolean nearWater(int position) {
        return field.beside(position, Terrain.WATER) || field.beside(position, Terrain.RIVER);
    }

    private int crossing(int position) {
        for (int axis = 0; axis < 2; axis++) {
            int along = field.steps[axis];
            int across = field.steps[1 - axis];
            if (field.tiles[position - along] == Terrain.MOUNTAINS
                    && field.tiles[position + along] == Terrain.MOUNTAINS
                    && field.tiles[position - across] == Terrain.PLAIN
                    && field.tiles[position + across] == Terrain.PLAIN) {
                return across;
            }
        }
        return 0;
    }
}
