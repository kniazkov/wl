package com.kniazkov.war.rules.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Predicate;

/**
 * Один поиск в ширину от всех доступных выходов. Обход продолжается по запросу и допускает обходные
 * пути за пределами текущего кольца. Каждая клетка проверяется на проходимость не более одного раза.
 */
final class ReachableCells {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final byte UNKNOWN = 0;
    private static final byte BLOCKED = 1;
    private static final byte PASSABLE = 2;
    private static final byte REACHED = 3;
    private final int wall;

    private final WorldMap map;
    private final Cell origin;
    private final Predicate<Cell> passable;
    private final byte[] status;
    private final ArrayDeque<Cell> queue = new ArrayDeque<>();

    private int radius;

    ReachableCells(WorldMap map, MapObject object, List<Cell> starts, Predicate<Cell> passable) {
        this.map = map;
        origin = object.origin();
        wall = object.type().size() - 1;
        this.passable = passable;
        status = new byte[map.size() * map.size()];
        for (Cell start : starts) {
            visit(start);
        }
    }

    boolean mayReach(int distance) {
        return !queue.isEmpty() || distance <= radius;
    }

    boolean contains(Cell target) {
        int goal = index(target);
        // Продвигаем поиск даже вдоль непроходимого кольца, чтобы заметить конец доступной области.
        if (status[goal] == UNKNOWN && !queue.isEmpty()) {
            expand();
        }
        while (!queue.isEmpty() && canVisit(target)) {
            expand();
        }
        return status[goal] == REACHED;
    }

    private boolean canVisit(Cell cell) {
        int index = index(cell);
        if (status[index] == UNKNOWN) {
            status[index] = passable.test(cell) ? PASSABLE : BLOCKED;
        }
        return status[index] == PASSABLE;
    }

    private void expand() {
        Cell current = queue.remove();
        for (Direction direction : DIRECTIONS) {
            Cell next = current.step(direction);
            if (map.contains(next) && canVisit(next)) {
                visit(next);
            }
        }
    }

    private void visit(Cell cell) {
        status[index(cell)] = REACHED;
        queue.add(cell);
        int dx = Math.max(origin.x() - cell.x(), cell.x() - origin.x() - wall);
        int dy = Math.max(origin.y() - cell.y(), cell.y() - origin.y() - wall);
        radius = Math.max(radius, Math.max(dx, dy));
    }

    private int index(Cell cell) {
        return cell.y() * map.size() + cell.x();
    }
}
