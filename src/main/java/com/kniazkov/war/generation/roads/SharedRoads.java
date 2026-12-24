package com.kniazkov.war.generation.roads;

import com.kniazkov.war.generation.roads.Neighbors.Link;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Объединяет соседние участки дорог, сохраняя все ветви и подходы к стенам. */
final class SharedRoads {
    private final RoadGrid grid;

    SharedRoads(RoadGrid grid) {
        this.grid = grid;
    }

    // Соседство с прежней сетью проверяем до пробной прокладки. Мост и оба берега неделимы.
    List<Integer> lay(List<Integer> route, Link link) {
        var change = new ArrayList<Integer>();
        var candidates = new ArrayList<Integer>();
        for (int i = 0; i < route.size(); i++) {
            int tile = route.get(i);
            if (!grid.roads[tile]) {
                change.add(tile);
                if (!crossing(route, i) && neighbor(tile) >= 0) {
                    candidates.add(tile);
                }
            }
        }
        for (int tile : change) {
            grid.roads[tile] = true;
        }
        trim(candidates, link);
        change.removeIf(tile -> !grid.roads[tile]);
        return change;
    }

    private void trim(List<Integer> candidates, Link link) {
        // После удаления соседней клетки ложная развилка может оказаться простым дублем.
        boolean removed;
        do {
            removed = false;
            for (int tile : candidates) {
                if (grid.roads[tile] && !junction(tile) && access(tile, link.from()) && access(tile, link.to())
                        && joined(tile)) {
                    grid.roads[tile] = false;
                    removed = true;
                }
            }
        } while (removed);
    }

    private boolean crossing(List<Integer> route, int i) {
        return grid.river[route.get(i)] || i > 0 && grid.river[route.get(i - 1)]
                || i + 1 < route.size() && grid.river[route.get(i + 1)];
    }

    private int neighbor(int tile) {
        for (int step : grid.steps) {
            if (grid.roads[tile + step]) {
                return tile + step;
            }
        }
        return -1;
    }

    // Без центра четыре прямые ветви превращаются в ромб из диагоналей.
    private boolean junction(int tile) {
        return grid.roads[tile - 1] && grid.roads[tile + 1]
                && grid.roads[tile - grid.stride] && grid.roads[tile + grid.stride];
    }

    private boolean access(int tile, int castle) {
        boolean gate = false;
        for (int other : grid.rings[castle]) {
            if (other == tile) {
                gate = true;
            } else if (grid.roads[other] && near(tile, other, 1)) {
                return true;
            }
        }
        return !gate;
    }

    // В квадрате 5 × 5 видна и соседняя диагональ. Дальний объезд не заменяет местный перекрёсток.
    private boolean joined(int tile) {
        var seen = reachableWithout(tile);
        for (int step : grid.steps) {
            if (grid.roads[tile + step] && !seen.contains(tile + step)) {
                return false;
            }
        }
        return true;
    }

    private Set<Integer> reachableWithout(int tile) {
        var seen = new HashSet<Integer>();
        var queue = new ArrayDeque<Integer>();
        // Среди соседей кандидата всегда есть участок прежней сети. Его никогда не удаляем.
        int first = neighbor(tile);
        seen.add(first);
        queue.add(first);
        while (!queue.isEmpty()) {
            int current = queue.remove();
            for (int step : grid.steps) {
                int next = current + step;
                if (next != tile && grid.roads[next] && near(tile, next, 2) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return seen;
    }

    private boolean near(int tile, int other, int radius) {
        return Math.abs(tile % grid.stride - other % grid.stride) <= radius
                && Math.abs(tile / grid.stride - other / grid.stride) <= radius;
    }
}
