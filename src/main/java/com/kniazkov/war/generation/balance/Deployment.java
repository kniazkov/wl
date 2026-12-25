package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Сбор полных волн на разных клетках у стен без прохода сквозь уже выставленные отряды. */
final class Deployment {
    private final Board board;
    private final int[] home;
    private final int[] queue;
    private final int[] parent;
    private final boolean[] occupied;

    Deployment(Board board, Cell origin) {
        this.board = board;
        home = board.square(origin);
        queue = new int[board.area];
        parent = new int[board.area];
        occupied = new boolean[board.area];
    }

    // Дальние позиции занимаем первыми. Если идём за благословениями, возвращаемся тем же путём.
    List<Cell> stage(Cell target, boolean temples) {
        int end = explore();
        int last = -1;
        var route = new ArrayList<Cell>();
        for (int i = 0; i < end; i++) {
            int tile = queue[i];
            if (temples && board.temples[tile] != 0) {
                var trip = path(tile);
                route.addAll(trip);
                for (int j = trip.size() - 2; j >= 0; j--) {
                    route.add(trip.get(j));
                }
            }
            for (int gate : board.walls.get(target)) {
                if (tile == gate) {
                    last = tile;
                }
            }
        }
        if (last < 0) {
            return List.of();
        }
        occupied[last] = true;
        route.addAll(path(last));
        return List.copyOf(route);
    }

    private int explore() {
        Arrays.fill(parent, -1);
        int[] costs = board.costs(MovementProfile.LAND);
        int end = 0;
        for (int tile : home) {
            queue[end++] = tile;
            parent[tile] = tile;
        }
        for (int i = 0; i < end; i++) {
            int from = queue[i];
            for (int step : board.steps) {
                int next = from + step;
                if (parent[next] < 0 && costs[next] > 0 && !occupied[next]) {
                    queue[end++] = next;
                    parent[next] = from;
                }
            }
        }
        return end;
    }

    private List<Cell> path(int tile) {
        var result = new ArrayList<Cell>();
        int current = tile;
        while (parent[current] != current) {
            result.add(board.cell(current));
            current = parent[current];
        }
        result.add(board.cell(current));
        Collections.reverse(result);
        return result;
    }
}
