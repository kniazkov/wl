package com.kniazkov.war.generation.roads;

import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;

/** Повторно используемый поиск по стоимости, затем по длине. Очищает только посещённые клетки. */
final class Paths {
    private record Visit(int tile, int cost, int length) {
    }

    private final PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingInt(Visit::cost)
            .thenComparingInt(Visit::length));
    private final int[] touched;
    private final int[] cost;
    private final int[] length;
    private final int[] parent;
    private final int[] shapes;
    private int count;

    Paths(int area) {
        touched = new int[area];
        cost = new int[area];
        length = new int[area];
        parent = new int[area];
        shapes = new int[area];
        Arrays.fill(cost, Integer.MAX_VALUE);
    }

    void clear() {
        queue.clear();
        for (int i = 0; i < count; i++) {
            cost[touched[i]] = Integer.MAX_VALUE;
        }
        count = 0;
    }

    int cost(int tile) {
        return cost[tile];
    }

    int length(int tile) {
        return length[tile];
    }

    int parent(int tile) {
        return parent[tile];
    }

    int shape(int tile) {
        return shapes[tile];
    }

    void offer(int tile, int from, int value, int steps) {
        offer(tile, from, value, steps, 0);
    }

    void offer(int tile, int from, int value, int steps, int shape) {
        if (value < cost[tile] || value == cost[tile] && steps < length[tile]) {
            if (cost[tile] == Integer.MAX_VALUE) {
                touched[count++] = tile;
            }
            cost[tile] = value;
            length[tile] = steps;
            parent[tile] = from;
            shapes[tile] = shape;
            queue.add(new Visit(tile, value, steps));
        } else if (value == cost[tile] && steps == length[tile] && shape < shapes[tile]) {
            parent[tile] = from;
            shapes[tile] = shape;
        }
    }

    int take() {
        while (!queue.isEmpty()) {
            var next = queue.remove();
            int tile = next.tile();
            if (cost[tile] == next.cost() && length[tile] == next.length()) {
                return tile;
            }
        }
        return -1;
    }

    int best(int[] ring) {
        int best = -1;
        for (int tile : ring) {
            if (cost[tile] != Integer.MAX_VALUE && (best < 0 || cheaper(tile, best))) {
                best = tile;
            }
        }
        return best;
    }

    private boolean cheaper(int tile, int other) {
        if (cost[tile] != cost[other]) {
            return cost[tile] < cost[other];
        }
        if (length[tile] != length[other]) {
            return length[tile] < length[other];
        }
        return shapes[tile] < shapes[other];
    }
}
