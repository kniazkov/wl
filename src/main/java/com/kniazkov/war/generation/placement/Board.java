package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.terrain.TerrainResult;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** Черновик одной расстановки. Непроходимая рамка разделяет противоположные края поля. */
final class Board {
    final TerrainResult.Ready terrain;
    final RandomGenerator random;
    final int size;
    final int stride;
    final int[] around;
    final int[] steps;
    final int[] waters;
    private final int[] clearance;
    final boolean[] reserved;
    final List<Integer> castles = new ArrayList<>();
    final List<Integer> starts = new ArrayList<>();
    private final WorldMapBuilder builder;

    Board(TerrainResult.Ready terrain, RandomGenerator random) {
        this.terrain = terrain;
        this.random = random;
        size = terrain.map().size();
        stride = size + 2;
        around = new int[] {1, stride + 1, stride, stride - 1, -1, -stride - 1, -stride, 1 - stride};
        steps = new int[stride * stride];
        waters = new int[steps.length];
        clearance = new int[steps.length];
        reserved = new boolean[steps.length];
        builder = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                copy(new Cell(x, y));
            }
        }
        for (var pass : terrain.passes()) {
            reserved[index(pass.first())] = true;
            reserved[index(pass.center())] = true;
            reserved[index(pass.second())] = true;
        }
    }

    private void copy(Cell cell) {
        int position = index(cell);
        WorldMap map = terrain.map();
        builder.terrain(cell, map.terrain(cell));
        steps[position] = MovementProfile.LAND.entryCost(map, cell).orElse(0);
        waters[position] = terrain.land().waterBody(cell).orElse(0);
        int edge = Math.min(Math.min(cell.x(), cell.y()), size - 1 - Math.max(cell.x(), cell.y()));
        clearance[position] = Math.min(6, 2 * edge);
    }

    int index(Cell cell) {
        return (cell.y() + 1) * stride + cell.x() + 1;
    }

    Cell cell(int position) {
        return new Cell(position % stride - 1, position / stride - 1);
    }

    boolean free(int position) {
        return steps[position] > 0 && !reserved[position];
    }

    int distance(int first, int second) {
        return Math.max(Math.abs(first % stride - second % stride), Math.abs(first / stride - second / stride));
    }

    int distanceToCastle(int position, int origin) {
        int dx = position % stride - origin % stride;
        int dy = position / stride - origin / stride;
        return Math.max(Math.max(-dx, dx - 1), Math.max(-dy, dy - 1));
    }

    void place(int position, Type type) {
        builder.place(new MapObject(type, cell(position)));
        leaveSpace(position, type.size());
        for (int y = 0; y < type.size(); y++) {
            for (int x = 0; x < type.size(); x++) {
                int tile = position + y * stride + x;
                reserved[tile] = true;
                steps[tile] = type == Type.RUINS ? 0 : 2;
            }
        }
        if (type == Type.CASTLE) {
            castles.add(position);
        }
    }

    // Близость края или другого объекта влияет на выбор, но не запрещает использовать тесное место.
    int crowding(int position) {
        return 6 - clearance[position];
    }

    private void leaveSpace(int position, int width) {
        int x = position % stride;
        int y = position / stride;
        for (int row = Math.max(1, y - 5); row <= Math.min(size, y + width + 4); row++) {
            for (int col = Math.max(1, x - 5); col <= Math.min(size, x + width + 4); col++) {
                int tile = row * stride + col;
                int gap = width == 1 ? distance(tile, position) : distanceToCastle(tile, position);
                clearance[tile] = Math.min(clearance[tile], gap);
            }
        }
    }

    WorldMap snapshot() {
        return builder.build();
    }
}
