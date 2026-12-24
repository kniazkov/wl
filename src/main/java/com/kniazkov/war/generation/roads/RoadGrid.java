package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.List;
import java.util.stream.StreamSupport;

/** Слои одной попытки. Цена строительства не зависит от уже построенных участков. */
final class RoadGrid {
    final WorldMap map;
    final int stride;
    final int[] steps;
    final int[] ground;
    final int[] archer;
    final int[] flight;
    final int[] building;
    final boolean[] river;
    final boolean[] roads;
    final List<MapObject> castles;
    final int[][] rings;
    final boolean[] besideRuins;

    RoadGrid(WorldMap map) {
        this.map = map;
        stride = map.size() + 2;
        steps = new int[] {1, stride + 1, stride, stride - 1, -1, -stride - 1, -stride, 1 - stride};
        int area = stride * stride;
        ground = new int[area];
        archer = new int[area];
        flight = new int[area];
        building = new int[area];
        river = new boolean[area];
        roads = new boolean[area];
        besideRuins = new boolean[area];
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                load(new Cell(x, y));
            }
        }
        castles = map.objects(Type.CASTLE);
        rings = castles.stream().map(this::ring).toArray(int[][]::new);
    }

    int index(Cell cell) {
        return (cell.y() + 1) * stride + cell.x() + 1;
    }

    Cell cell(int index) {
        return new Cell(index % stride - 1, index / stride - 1);
    }

    int[] square(Cell origin) {
        int i = index(origin);
        return new int[] {i, i + 1, i + stride, i + stride + 1};
    }

    private int[] ring(MapObject castle) {
        return StreamSupport.stream(map.ring(castle, 1).spliterator(), false).mapToInt(this::index).toArray();
    }

    private void load(Cell cell) {
        int i = index(cell);
        var object = map.objectAt(cell);
        if (object.isPresent() && object.get().type() == Type.RUINS) {
            for (int delta : steps) {
                besideRuins[i + delta] = true;
            }
            return;
        }
        if (object.isPresent() && object.get().type() == Type.CASTLE) {
            return;
        }
        ground[i] = MovementProfile.LAND.entryCost(map, cell).orElse(0);
        archer[i] = MovementProfile.ARCHER.entryCost(map, cell).orElse(0);
        flight[i] = MovementProfile.FLIGHT.entryCost(map, cell).orElseThrow();
        if (object.isEmpty()) {
            building[i] = ground[i];
            river[i] = map.terrain(cell) == Terrain.RIVER;
            roads[i] = map.hasRoad(cell);
        }
    }

    WorldMap snapshot() {
        var builder = new WorldMapBuilder(map.size());
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                copy(builder, new Cell(x, y));
            }
        }
        for (var type : Type.values()) {
            map.objects(type).forEach(builder::place);
        }
        for (var castle : castles) {
            var exits = map.shipExits(castle.origin());
            if (!exits.isEmpty()) {
                builder.shipOutlet(castle.origin(), exits.getFirst());
            }
        }
        return builder.build();
    }

    private void copy(WorldMapBuilder builder, Cell cell) {
        builder.terrain(cell, map.terrain(cell));
        int i = index(cell);
        if (roads[i]) {
            if (river[i]) {
                builder.bridge(cell);
            } else {
                builder.road(cell);
            }
        }
    }
}
