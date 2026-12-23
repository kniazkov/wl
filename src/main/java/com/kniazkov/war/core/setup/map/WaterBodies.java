package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.WorldMap;
import java.util.ArrayDeque;

/**
 * Временная нумерация водоёмов при сборке карты. Каждую связанную область обходим не более одного раза.
 */
final class WaterBodies {
    private final WorldMap map;
    private final Grid grid;
    private final int[] labels;

    WaterBodies(WorldMap map) {
        this.map = map;
        grid = new Grid(map.size());
        labels = new int[grid.area()];
    }

    int label(Cell water) {
        int index = grid.index(water);
        if (labels[index] == 0) {
            mark(water, index + 1);
        }
        return labels[index];
    }

    private void mark(Cell start, int label) {
        var queue = new ArrayDeque<Cell>();
        Direction[] directions = Direction.values();
        labels[grid.index(start)] = label;
        queue.add(start);
        while (!queue.isEmpty()) {
            Cell cell = queue.remove();
            for (Direction direction : directions) {
                Cell next = cell.step(direction);
                if (grid.contains(next) && labels[grid.index(next)] == 0 && map.waterway(next)) {
                    labels[grid.index(next)] = label;
                    queue.add(next);
                }
            }
        }
    }
}
