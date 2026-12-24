package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.Arrays;
import java.util.random.RandomGenerator;

/** Рабочие клетки одной попытки. Пустая рамка шириной в клетку исключает переход через край. */
final class Field {
    final int size;
    final int stride;
    final Terrain[] tiles;
    final int[] steps;
    final int[] neighbors;
    final RandomGenerator random;

    Field(int size, RandomGenerator random) {
        this.size = size;
        this.random = random;
        stride = size + 2;
        tiles = new Terrain[stride * stride];
        steps = new int[] {1, stride, -1, -stride};
        neighbors = new int[] {1, stride + 1, stride, stride - 1, -1, -stride - 1, -stride, 1 - stride};
        for (int index = 0; index < size * size; index++) {
            tiles[position(index)] = Terrain.WATER;
        }
    }

    int position(int index) {
        return (index / size + 1) * stride + index % size + 1;
    }

    Cell cell(int position) {
        return new Cell(position % stride - 1, position / stride - 1);
    }

    int position(Cell cell) {
        return (cell.y() + 1) * stride + cell.x() + 1;
    }

    int[] shuffled(Terrain kind) {
        int[] positions = new int[tiles.length];
        int count = 0;
        for (int index = 0; index < tiles.length; index++) {
            if (tiles[index] == kind) {
                int slot = random.nextInt(count + 1);
                positions[count++] = positions[slot];
                positions[slot] = index;
            }
        }
        return Arrays.copyOf(positions, count);
    }

    boolean beside(int position, Terrain type) {
        for (int step : neighbors) {
            if (tiles[position + step] == type) {
                return true;
            }
        }
        return false;
    }

    WorldMap snapshot() {
        var builder = new WorldMapBuilder(size);
        for (int index = 0; index < size * size; index++) {
            int position = position(index);
            builder.terrain(cell(position), tiles[position]);
        }
        return builder.build();
    }
}
