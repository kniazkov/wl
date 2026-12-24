package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Пешеходные районы с замками после постройки мостов. Охраняемые руины закрыты. */
final class Shores {
    private final RoadGrid grid;
    private final Landmasses land;
    private final int[] regions;
    private final Map<Integer, Set<Integer>> shores = new HashMap<>();
    private final Map<Integer, Set<Integer>> routes = new HashMap<>();
    private final int count;
    private final Set<Cell> ports;

    Shores(RoadGrid grid, Landmasses land) {
        this.grid = grid;
        this.land = land;
        regions = new int[grid.ground.length];
        for (var castle : grid.castles) {
            for (int tile : grid.square(castle.origin())) {
                regions[tile] = -1;
            }
        }
        int total = 0;
        int[] queue = new int[regions.length];
        for (var castle : grid.castles) {
            int first = grid.index(castle.origin());
            if (regions[first] < 0) {
                label(first, ++total, queue);
            }
        }
        count = total;
        ports = findPorts();
    }

    // Разметка геометрическая. Для проверки захвата нужных нейтральных городов потребуются гарнизоны.
    private void label(int first, int number, int[] queue) {
        queue[0] = first;
        regions[first] = number;
        int end = 1;
        for (int i = 0; i < end; i++) {
            int tile = queue[i];
            if (grid.roads[tile] && grid.river[tile]) {
                coast(tile, number);
            }
            for (int step : grid.steps) {
                int next = tile + step;
                if (unvisited(next)) {
                    queue[end++] = next;
                    regions[next] = number;
                } else if (regions[next] == 0 && grid.flight[next] > 0) {
                    coast(next, number);
                }
            }
        }
    }

    private boolean unvisited(int tile) {
        return regions[tile] < 0 || regions[tile] == 0 && grid.ground[tile] > 0;
    }

    private void coast(int tile, int number) {
        var water = land.waterBody(grid.cell(tile));
        water.ifPresent(sea -> shores.computeIfAbsent(sea, key -> new HashSet<>()).add(number));
    }

    Set<Cell> ports() {
        return ports;
    }

    private Set<Cell> findPorts() {
        var benefit = new CrossingBenefit(grid);
        var ports = new HashSet<Cell>();
        for (MapObject castle : grid.castles) {
            Cell origin = castle.origin();
            var exits = grid.map.shipExits(origin);
            if (!exits.isEmpty()) {
                int sea = land.waterBody(exits.getFirst()).orElseThrow();
                var targets = shores.getOrDefault(sea, Set.of());
                if (targets.size() > 1 || benefit.useful(origin)) {
                    ports.add(origin);
                    int from = regions[grid.index(origin)];
                    routes.computeIfAbsent(from, key -> new HashSet<>()).addAll(targets);
                }
            }
        }
        return Set.copyOf(ports);
    }

    boolean requiresFlight(Cell start) {
        var seen = new HashSet<Integer>();
        var queue = new ArrayDeque<Integer>();
        queue.add(regions[grid.index(start)]);
        while (!queue.isEmpty()) {
            int region = queue.removeFirst();
            if (seen.add(region)) {
                queue.addAll(routes.getOrDefault(region, Set.of()));
            }
        }
        return seen.size() < count;
    }

    // Ищем только нейтральные цели, к стенам которых можно дойти без захвата другого замка.
    List<Cell> neighbors(Cell start, List<Cell> starts) {
        boolean[] reached = new boolean[regions.length];
        int[] queue = new int[regions.length];
        int end = 0;
        for (int tile : grid.square(start)) {
            queue[end++] = tile;
            reached[tile] = true;
        }
        for (int i = 0; i < end; i++) {
            for (int step : grid.steps) {
                int next = queue[i] + step;
                if (grid.ground[next] > 0 && !reached[next]) {
                    reached[next] = true;
                    queue[end++] = next;
                }
            }
        }
        var targets = new ArrayList<Cell>();
        for (int i = 0; i < grid.castles.size(); i++) {
            Cell origin = grid.castles.get(i).origin();
            if (!starts.contains(origin) && Arrays.stream(grid.rings[i]).anyMatch(tile -> reached[tile])) {
                targets.add(origin);
            }
        }
        return List.copyOf(targets);
    }
}
