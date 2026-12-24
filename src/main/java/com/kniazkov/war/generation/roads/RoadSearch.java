package com.kniazkov.war.generation.roads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** Поиск от первого кольца до первого кольца. Каждая клетка, включая общую, оплачивается один раз. */
final class RoadSearch {
    private final RoadGrid grid;
    private final Crossings crossings;
    final Paths paths;
    final boolean[] avoid;

    RoadSearch(RoadGrid grid, RandomGenerator random) {
        this.grid = grid;
        crossings = new Crossings(grid, random);
        paths = new Paths(grid.ground.length);
        avoid = new boolean[grid.ground.length];
    }

    // Цену земли всегда берём до строительства. Если фронт исчерпан, дальних соседей уже нет.
    boolean scan(int castle, int limit, boolean bridges) {
        paths.clear();
        for (int tile : grid.rings[castle]) {
            if (grid.building[tile] > 0 && !avoid[tile]) {
                paths.offer(tile, -1, grid.building[tile], 1);
            }
        }
        int tile = paths.take();
        while (tile >= 0 && paths.cost(tile) <= limit) {
            for (int step : grid.steps) {
                extend(tile, step, bridges);
            }
            tile = paths.take();
        }
        return tile >= 0;
    }

    private void extend(int tile, int step, boolean bridges) {
        int next = tile + step;
        int span = 0;
        while (grid.river[next]) {
            if (!crossings.allows(next, step) || avoid[next] || !bridges && !grid.roads[next]) {
                return;
            }
            span++;
            next += step;
        }
        if (grid.building[next] > 0 && !avoid[next]) {
            int cost = paths.cost(tile) + span + grid.building[next];
            paths.offer(next, tile, cost, paths.length(tile) + span + 1, shape(tile, step, span));
        }
    }

    // При одинаковой цене и длине избегаем лишних поворотов и чередования диагоналей.
    private int shape(int tile, int step, int span) {
        int penalty = Math.abs(step) == 1 || Math.abs(step) == grid.stride ? 0 : span + 1;
        int previous = paths.parent(tile);
        if (previous >= 0 && tile - previous != step * (paths.length(tile) - paths.length(previous))) {
            penalty += 2;
        }
        return paths.shape(tile) + penalty;
    }

    List<Integer> route(int from, int to, int limit, boolean bridges) {
        scan(from, limit, bridges);
        int end = paths.best(grid.rings[to]);
        if (end < 0 || paths.cost(end) > limit) {
            return List.of();
        }
        var result = new ArrayList<Integer>(paths.length(end));
        while (end >= 0) {
            result.add(end);
            int parent = paths.parent(end);
            if (parent >= 0) {
                int steps = paths.length(end) - paths.length(parent);
                int step = (end - parent) / steps;
                for (int i = 1; i < steps; i++) {
                    result.add(end - step * i);
                }
            }
            end = parent;
        }
        Collections.reverse(result);
        return result;
    }
}
