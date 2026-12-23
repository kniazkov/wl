package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Arrays;
import java.util.Optional;
import java.util.stream.StreamSupport;

/**
 * Общие для всех целей связи и цены входа. Все клетки замка образуют одну вершину.
 * Индекс вершины совпадает с индексом верхней левой клетки объекта или обычной клетки.
 */
final class MovementGraph {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final MovementProfile[] PROFILES = MovementProfile.values();

    private final WorldMap map;
    private final int[] vertices;
    private final int[][] neighbors;
    private final byte[][] costs;

    MovementGraph(WorldMap map) {
        this.map = map;
        int area = map.size() * map.size();
        vertices = new int[area];
        neighbors = new int[area][];
        costs = new byte[PROFILES.length][area];
        for (int index = 0; index < area; index++) {
            Cell cell = coordinates(index);
            Cell origin = map.objectAt(cell).map(MapObject::origin).orElse(cell);
            vertices[index] = origin.y() * map.size() + origin.x();
        }
        for (int index = 0; index < area; index++) {
            if (vertices[index] == index) {
                prepare(index, coordinates(index));
            }
        }
    }

    int area() {
        return vertices.length;
    }

    int vertex(Cell cell) {
        if (!map.contains(cell)) {
            throw new IndexOutOfBoundsException(cell.toString());
        }
        return vertices[cell.y() * map.size() + cell.x()];
    }

    Cell targetId(MapObject object) {
        return target(object.origin())
                .filter(placed -> placed.type() == object.type())
                .map(MapObject::origin)
                .orElseThrow(() -> new IllegalArgumentException("На карте нет объекта " + object));
    }

    Optional<MapObject> target(Cell id) {
        return map.objectById(id);
    }

    int degree(int vertex) {
        return neighbors[vertex].length;
    }

    int neighbor(int vertex, int offset) {
        return neighbors[vertex][offset];
    }

    /** Нулевая цена обозначает недоступную вершину. */
    int cost(MovementProfile profile, int vertex) {
        return costs[profile.ordinal()][vertex];
    }

    private Cell coordinates(int index) {
        return new Cell(index % map.size(), index / map.size());
    }

    private void prepare(int vertex, Cell cell) {
        for (MovementProfile profile : PROFILES) {
            costs[profile.ordinal()][vertex] = (byte) profile.entryCost(map, cell).orElse(0);
        }
        neighbors[vertex] = map.objectAt(cell).map(this::aroundObject).orElseGet(() -> aroundCell(cell));
    }

    private int[] aroundObject(MapObject object) {
        return StreamSupport.stream(map.ring(object, 1).spliterator(), false)
                .mapToInt(this::vertex)
                .distinct()
                .toArray();
    }

    private int[] aroundCell(Cell cell) {
        int[] adjacent = new int[DIRECTIONS.length];
        int count = 0;
        for (Direction direction : DIRECTIONS) {
            Cell next = cell.step(direction);
            if (map.contains(next)) {
                adjacent[count++] = vertex(next);
            }
        }
        // Несколько соседей могут принадлежать одному замку.
        Arrays.sort(adjacent, 0, count);
        int unique = 0;
        for (int index = 0; index < count; index++) {
            if (unique == 0 || adjacent[index] != adjacent[unique - 1]) {
                adjacent[unique++] = adjacent[index];
            }
        }
        return unique == adjacent.length ? adjacent : Arrays.copyOf(adjacent, unique);
    }
}
