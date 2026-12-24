package com.kniazkov.war.generation.roads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.random.RandomGenerator;

/** Намечает поперечные переправы до поиска соседей, чтобы дорога не петляла вдоль дешёвого русла. */
final class Crossings {
    private record Site(int start, int step, int width, int priority) {
    }

    private static final int SPACING = 5;

    private final RoadGrid grid;
    private final int[] axis;
    private final int[] queue = new int[(SPACING * 2 + 1) * (SPACING * 2 + 1)];
    private final int[] visited;

    Crossings(RoadGrid grid, RandomGenerator random) {
        this.grid = grid;
        axis = new int[grid.river.length];
        visited = new int[axis.length];
        var sites = new ArrayList<Site>();
        int[] directions = {1, grid.stride, grid.stride - 1, grid.stride + 1};
        for (int i = 0; i < axis.length; i++) {
            if (grid.river[i]) {
                for (int step : directions) {
                    int width = width(i, step);
                    if (width > 0) {
                        int priority = step == 1 || step == grid.stride ? width : width + 2;
                        sites.add(new Site(i, step, width, priority));
                    }
                }
            }
        }
        Collections.shuffle(sites, random);
        sites.sort(Comparator.comparingInt(Site::priority));
        boolean[] nearby = new boolean[axis.length];
        for (var site : sites) {
            select(site, nearby);
        }
    }

    boolean allows(int tile, int step) {
        return axis[tile] == Math.abs(step);
    }

    private int width(int tile, int step) {
        if (grid.building[tile - step] == 0) {
            return 0;
        }
        int width = grid.river[tile + step] ? 2 : 1;
        return grid.building[tile + width * step] > 0 ? width : 0;
    }

    private void select(Site site, boolean[] nearby) {
        int last = site.start() + (site.width() - 1) * site.step();
        if (!nearby[site.start()] && !nearby[last]) {
            for (int i = site.start(); i <= last; i += site.step()) {
                axis[i] = site.step();
                reserve(i, nearby);
            }
        }
    }

    // Отмеряем расстояние вдоль русла. Соседнюю реку за узким участком суши это не затрагивает.
    private void reserve(int position, boolean[] nearby) {
        int count = 1;
        int cursor = 0;
        queue[0] = position;
        visited[position] = position;
        nearby[position] = true;
        for (int distance = 0; distance < SPACING; distance++) {
            int end = count;
            while (cursor < end) {
                int tile = queue[cursor++];
                for (int step : grid.steps) {
                    int next = tile + step;
                    if (grid.river[next] && visited[next] != position) {
                        visited[next] = position;
                        nearby[next] = true;
                        queue[count++] = next;
                    }
                }
            }
        }
    }
}
