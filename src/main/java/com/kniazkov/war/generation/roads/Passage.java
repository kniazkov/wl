package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

/** Один рейс от любой клетки спуска. Сохраняем недоминируемые остатки очков пассажира и корабля. */
final class Passage {
    private static final int SHIP = 20;
    private static final int MAN = 12;

    private record Arrival(int tile, int sailed, int spent, Arrival previous) {
    }

    private final RoadGrid grid;
    private final boolean[] water;
    private final int[] distance;
    private final int[] queue;
    private final Arrival[] best;
    private final Queue<Arrival> pending = new ArrayDeque<>();
    private int count;

    Passage(RoadGrid grid) {
        this.grid = grid;
        water = new boolean[grid.ground.length];
        distance = new int[water.length];
        queue = new int[water.length];
        best = new Arrival[water.length];
        Arrays.fill(distance, -1);
        for (int y = 0; y < grid.map.size(); y++) {
            for (int x = 0; x < grid.map.size(); x++) {
                var cell = new Cell(x, y);
                water[grid.index(cell)] = grid.map.waterway(cell);
            }
        }
    }

    void sail(List<Cell> exits, Paths walking) {
        for (int i = 0; i < count; i++) {
            int tile = queue[i];
            distance[tile] = -1;
            best[tile] = null;
        }
        count = 0;
        for (Cell exit : exits) {
            visit(grid.index(exit), 0);
        }
        for (int i = 0; i < count; i++) {
            int tile = queue[i];
            embark(tile, walking);
            for (int step : grid.steps) {
                visit(tile + step, distance[tile] + 1);
            }
        }
        while (!pending.isEmpty()) {
            advance(pending.remove());
        }
    }

    private void visit(int tile, int length) {
        if (water[tile] && distance[tile] < 0) {
            distance[tile] = length;
            queue[count++] = tile;
        }
    }

    // Можно сразу отправиться от стен. Более поздняя встреча нужна только в том же раунде,
    // если пеший подход к кораблю позволяет сохранить больше очков у пассажира.
    private void embark(int tile, Paths walking) {
        int first = round(distance[tile]) * MAN;
        int time = walking.cost(tile);
        if (grid.ground[tile] == 0) {
            for (int step : grid.steps) {
                time = Math.min(time, walking.cost(tile + step));
            }
            if (time == Integer.MAX_VALUE) {
                return;
            }
            time = pay(Math.max(first, time), 2);
        }
        if (time <= first + MAN) {
            offer(tile, distance[tile], Math.max(time, first));
        }
    }

    private void advance(Arrival current) {
        int sailed = current.sailed() + 1;
        int first = round(sailed) * MAN;
        int spent = Math.min(first + MAN, Math.max(first, current.spent()) + 1);
        for (int step : grid.steps) {
            int tile = current.tile() + step;
            if (distance[tile] >= 0 && round(distance[tile]) == round(sailed)) {
                offer(tile, sailed, spent);
            }
        }
    }

    private void offer(int tile, int sailed, int spent) {
        for (Arrival other = best[tile]; other != null; other = other.previous()) {
            if (other.sailed() <= sailed && other.spent() <= spent) {
                return;
            }
        }
        best[tile] = new Arrival(tile, sailed, spent, best[tile]);
        pending.add(best[tile]);
    }

    int time(int tile) {
        int result = Integer.MAX_VALUE;
        for (var at = best[tile]; at != null; at = at.previous()) {
            result = Math.min(result, at.spent());
        }
        return result;
    }

    void unload(Paths walking) {
        for (int i = 0; i < count; i++) {
            int tile = queue[i];
            int arrival = time(tile);
            if (grid.ground[tile] > 0) {
                walking.offer(tile, -1, arrival, 0);
            } else {
                for (int step : grid.steps) {
                    int to = tile + step;
                    if (grid.ground[to] > 0) {
                        walking.offer(to, -1, pay(arrival, 2), 0);
                    }
                }
            }
        }
    }

    private int round(int sailed) {
        return (sailed - 1) / SHIP;
    }

    static int pay(int spent, int cost) {
        int left = MAN - spent % MAN;
        return spent + (left < cost ? left : 0) + cost;
    }
}
