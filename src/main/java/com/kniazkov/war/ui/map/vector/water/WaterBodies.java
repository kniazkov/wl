package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Индекс кардинальных компонент WATER; диагональные шаги игры сюда не включаются. */
final class WaterBodies {
    private final LandscapeGeometry geography;
    private final int[] ids;
    private final List<WaterBody> bodies;

    WaterBodies(LandscapeGeometry geography) {
        this.geography = geography;
        int size = geography.size();
        ids = new int[size * size];
        Arrays.fill(ids, -1);
        var result = new ArrayList<WaterBody>();
        var queue = new int[ids.length];
        for (int index = 0; index < ids.length; index++) {
            if (index % size == 0) {
                WaterTopology.checkpoint();
            }
            if (ids[index] == -1 && geography.terrain(cell(index)) == Terrain.WATER) {
                result.add(explore(index, result.size(), queue));
            }
        }
        bodies = List.copyOf(result);
    }

    private Cell cell(int index) {
        return new Cell(index % geography.size(), index / geography.size());
    }

    private WaterBody explore(int first, int id, int[] queue) {
        int count = 1;
        queue[0] = first;
        ids[first] = id;
        boolean edge = false;
        for (int head = 0; head < count; head++) {
            if ((head & 255) == 0) {
                WaterTopology.checkpoint();
            }
            var owner = cell(queue[head]);
            for (int ordinal = 0; ordinal < 4; ordinal++) {
                var other = owner.step(WaterSide.at(ordinal).outward());
                if (!geography.contains(other)) {
                    edge = true;
                } else if (geography.terrain(other) == Terrain.WATER) {
                    int index = other.y() * geography.size() + other.x();
                    if (ids[index] == -1) {
                        ids[index] = id;
                        queue[count++] = index;
                    }
                }
            }
        }
        return new WaterBody(cell(first), count, edge);
    }

    List<WaterBody> all() {
        return bodies;
    }

    Optional<WaterBody> body(Cell cell) {
        if (!geography.contains(cell)) {
            return Optional.empty();
        }
        int id = ids[cell.y() * geography.size() + cell.x()];
        return id < 0 ? Optional.empty() : Optional.of(bodies.get(id));
    }
}
