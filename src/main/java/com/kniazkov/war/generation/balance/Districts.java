package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.generation.validation.Landmasses;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Связность после строительства. Мост принадлежит и наземному району, и судоходному руслу. */
final class Districts {
    private final Board board;
    private final Landmasses land;
    private final int[] district;
    private final int[] queue;
    private final Map<Integer, Set<Integer>> shores = new HashMap<>();
    private final Set<Integer> settled = new HashSet<>();
    private final boolean[] flight;

    Districts(Board board, Landmasses land) {
        this.board = board;
        this.land = land;
        district = new int[board.area];
        queue = new int[board.area];
        flight = new boolean[board.area];
        for (Cell cell : board.walls.keySet()) {
            int origin = board.index(cell);
            if (district[origin] == 0) {
                settled.add(origin);
                walk(origin);
            }
        }
        fly(board.index(board.walls.keySet().iterator().next()));
    }

    private void walk(int origin) {
        int[] ground = board.costs(MovementProfile.LAND);
        int[] air = board.costs(MovementProfile.FLIGHT);
        queue[0] = origin;
        district[origin] = origin;
        int end = 1;
        for (int i = 0; i < end; i++) {
            int tile = queue[i];
            if (board.map.hasBridge(board.cell(tile))) {
                coast(tile, origin);
            }
            for (int step : board.steps) {
                int to = tile + step;
                if (district[to] == 0) {
                    if (ground[to] > 0 || board.castle[to]) {
                        district[to] = origin;
                        queue[end++] = to;
                    } else if (air[to] > 0) {
                        coast(to, origin);
                    }
                }
            }
        }
    }

    private void coast(int tile, int origin) {
        var water = land.waterBody(board.cell(tile));
        water.ifPresent(sea -> shores.computeIfAbsent(sea, key -> new HashSet<>()).add(origin));
    }

    private void fly(int origin) {
        int[] air = board.costs(MovementProfile.FLIGHT);
        queue[0] = origin;
        flight[origin] = true;
        int end = 1;
        for (int i = 0; i < end; i++) {
            for (int step : board.steps) {
                int to = queue[i] + step;
                if (!flight[to] && (air[to] > 0 || board.castle[to])) {
                    flight[to] = true;
                    queue[end++] = to;
                }
            }
        }
    }

    int region(Cell origin) {
        return district[board.index(origin)];
    }

    Set<Integer> destinations(Cell town) {
        var exits = board.map.shipExits(town);
        if (exits.isEmpty()) {
            return Set.of();
        }
        int sea = land.waterBody(exits.getFirst()).orElseThrow();
        return shores.getOrDefault(sea, Set.of());
    }

    boolean all(Set<Integer> regions) {
        return regions.containsAll(settled);
    }

    boolean connected() {
        return board.walls.keySet().stream().allMatch(origin -> flight[board.index(origin)]);
    }

    // После подтверждения доступа ко всем замкам каждой стороне доступно и производство летающих воинов.
    int blocked() {
        int count = 0;
        for (var type : new Type[] {Type.TEMPLE, Type.LIBRARY}) {
            for (var site : board.map.objects(type)) {
                if (!flight[board.index(site.origin())]) {
                    count++;
                }
            }
        }
        for (var ring : board.ruins) {
            if (Arrays.stream(ring).noneMatch(tile -> flight[tile])) {
                count++;
            }
        }
        return count;
    }
}
