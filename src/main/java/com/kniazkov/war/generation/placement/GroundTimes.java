package com.kniazkov.war.generation.placement;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Самое раннее прибытие по суше от любого из уже добавленных замков. */
final class GroundTimes {
    private record Visit(int position, int time) {
    }

    private final Board board;
    private final int points;
    private final int[] arrival;

    GroundTimes(Board board, int points) {
        this.board = board;
        this.points = points;
        arrival = new int[board.steps.length];
        Arrays.fill(arrival, Integer.MAX_VALUE);
    }

    int at(int tile) {
        return arrival[tile];
    }

    // В первом кольце у стен четыре клетки вдоль каждой стороны, включая углы.
    boolean near(int origin) {
        int stride = board.stride;
        int limit = 2 * points;
        for (int offset = -1; offset <= 2; offset++) {
            if (at(origin - stride + offset) <= limit || at(origin + 2 * stride + offset) <= limit
                    || at(origin + offset * stride - 1) <= limit || at(origin + offset * stride + 2) <= limit) {
                return true;
            }
        }
        return false;
    }

    void add(List<Integer> origins, int limit) {
        var queue = new PriorityQueue<>(Comparator.comparingInt(Visit::time));
        for (int origin : origins) {
            for (int tile : new int[] {origin, origin + 1, origin + board.stride, origin + board.stride + 1}) {
                arrival[tile] = 0;
                queue.add(new Visit(tile, 0));
            }
        }
        while (!queue.isEmpty()) {
            var step = queue.remove();
            if (step.time() != arrival[step.position()]) {
                continue;
            }
            for (int offset : board.around) {
                int next = step.position() + offset;
                int cost = board.steps[next];
                if (cost > 0) {
                    int time = advance(step.time(), cost);
                    if (time <= limit && time < arrival[next]) {
                        arrival[next] = time;
                        queue.add(new Visit(next, time));
                    }
                }
            }
        }
    }

    int advance(int time, int cost) {
        int remaining = points - time % points;
        return time + cost + (remaining < cost ? remaining : 0);
    }
}
