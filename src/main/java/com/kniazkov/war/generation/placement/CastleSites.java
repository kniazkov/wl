package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.newgame.Geography;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/** Площадки 2 × 2. Разделяет географические острова и проходимые пешком районы внутри них. */
final class CastleSites {
    record Site(int position, int water) {
    }

    record District(int area, List<Site> sites) {
        boolean coastal(int sea) {
            return sea != 0 && sites.stream().anyMatch(site -> site.water() == sea);
        }
    }

    record Island(int number, int area, List<District> districts) {
    }

    private final Board board;
    private final Geography geography;
    private final List<Island> islands;
    private final Map<Integer, Coast> shores = new HashMap<>();
    private final int sea;

    CastleSites(Board board, Geography geography) {
        this.board = board;
        this.geography = geography;
        var areas = board.terrain.land().areas();
        islands = IntStream.range(0, areas.size())
                .mapToObj(i -> new Island(i + 1, areas.get(i), new ArrayList<>())).toList();
        int[] queue = new int[board.steps.length];
        boolean[] seen = new boolean[queue.length];
        for (int i = 0; i < queue.length; i++) {
            if (board.steps[i] > 0 && !seen[i]) {
                survey(i, queue, seen);
            }
        }
        sea = shores.values().stream().max(Comparator.comparingInt(Coast::major)
                .thenComparingInt(c -> c.islands.size()).thenComparingInt(c -> c.sites)
                .thenComparingInt(c -> c.water)).map(c -> c.water).orElse(0);
    }

    int sea() {
        return sea;
    }

    boolean small(int island) {
        return geography != Geography.ARCHIPELAGO && 10 * islands.get(island - 1).area()
                <= board.terrain.land().land();
    }

    List<Island> available() {
        return islands.stream().filter(island -> !island.districts().isEmpty())
                .filter(this::accessible).toList();
    }

    private boolean accessible(Island island) {
        return geography == Geography.MAINLAND && sea == 0 && !small(island.number())
                || island.districts().stream().anyMatch(d -> d.coastal(sea));
    }

    private void survey(int start, int[] queue, boolean[] seen) {
        int island = board.terrain.land().island(board.cell(start)).orElseThrow();
        var sites = new ArrayList<Site>();
        int count = 1;
        queue[0] = start;
        seen[start] = true;
        for (int i = 0; i < count; i++) {
            int current = queue[i];
            if (fits(current)) {
                register(sites, current, island);
            }
            for (int offset : board.around) {
                int next = current + offset;
                if (board.steps[next] > 0 && !seen[next]) {
                    seen[next] = true;
                    queue[count++] = next;
                }
            }
        }
        if (!sites.isEmpty()) {
            islands.get(island - 1).districts().add(new District(count, sites));
        }
    }

    private boolean fits(int position) {
        return board.free(position) && board.free(position + 1)
                && board.free(position + board.stride) && board.free(position + board.stride + 1);
    }

    private void register(List<Site> sites, int position, int island) {
        int water = coast(position);
        if (water >= 0) {
            sites.add(new Site(position, water));
            if (water > 0) {
                var shore = shores.computeIfAbsent(water, Coast::new);
                shore.sites++;
                if (shore.islands.add(island) && !small(island)) {
                    shore.major++;
                }
            }
        }
    }

    // Учитываем двенадцать клеток у стен, включая углы. Избегаем неоднозначных выходов.
    private int coast(int position) {
        int water = 0;
        for (int y = -1; y <= 2; y++) {
            for (int x = -1; x <= 2; x++) {
                int other = board.waters[position + y * board.stride + x];
                if (other > 0) {
                    if (water > 0 && water != other) {
                        return -1;
                    }
                    water = other;
                }
            }
        }
        return water;
    }

    private static final class Coast {
        private final int water;
        private final Set<Integer> islands = new HashSet<>();
        private int sites;
        private int major;

        Coast(int water) {
            this.water = water;
        }

        int major() {
            return major;
        }
    }
}
