package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Связность по фактическим дорожным клеткам, включая диагональные контакты и общие участки. */
final class Network {
    private final int[] parent;
    private final int[] sizes;
    private final List<Cell> isolated = new ArrayList<>();
    private int trunks;

    Network(RoadGrid grid, int[] groups, int count) {
        int offset = grid.roads.length;
        parent = new int[offset + count + 1];
        sizes = new int[count + 1];
        Arrays.setAll(parent, i -> i);
        joinRoads(grid);
        connectCastles(grid, groups, offset);
        summarize(offset, count);
    }

    private void joinRoads(RoadGrid grid) {
        for (int i = 0; i < grid.roads.length; i++) {
            if (grid.roads[i]) {
                for (int step : grid.steps) {
                    if (grid.roads[i + step] && step < 0) {
                        join(i, i + step);
                    }
                }
            }
        }
    }

    private void connectCastles(RoadGrid grid, int[] groups, int offset) {
        for (int i = 0; i < groups.length; i++) {
            boolean served = false;
            for (int tile : grid.rings[i]) {
                if (grid.roads[tile]) {
                    served = true;
                    if (groups[i] != 0) {
                        join(offset + groups[i], tile);
                    }
                }
            }
            if (!served) {
                isolated.add(grid.castles.get(i).origin());
            }
        }
    }

    private void summarize(int offset, int count) {
        for (int group = 1; group <= count; group++) {
            int root = root(offset + group);
            if (sizes[root - offset]++ > 0) {
                trunks++;
            }
        }
    }

    private int root(int tile) {
        int current = tile;
        while (parent[current] != current) {
            parent[current] = parent[parent[current]];
            current = parent[current];
        }
        return current;
    }

    private void join(int a, int b) {
        int first = root(a);
        int second = root(b);
        parent[Math.min(first, second)] = Math.max(first, second);
    }

    boolean separate(int a, int b) {
        int offset = parent.length - sizes.length;
        return root(offset + a) != root(offset + b);
    }

    int connected(int group) {
        int offset = parent.length - sizes.length;
        return sizes[root(offset + group) - offset] > 1 ? 1 : 0;
    }

    int trunks() {
        return trunks;
    }

    List<Cell> isolated() {
        return List.copyOf(isolated);
    }
}
