package com.kniazkov.war.generation.roads;

import java.util.random.RandomGenerator;

/** Ближайшие пары по цене исходной местности. Дальние области раскрываются только при необходимости. */
final class Neighbors {
    record Link(int from, int to, int cost, int length, int connected, long draw) {
        boolean better(Link other) {
            if (cost != other.cost) {
                return cost < other.cost;
            }
            if (length != other.length) {
                return length < other.length;
            }
            if (connected != other.connected) {
                return connected < other.connected;
            }
            return draw < other.draw;
        }
    }

    private final RoadSearch search;
    private final RoadGrid grid;
    private final Link[][] links;
    private final boolean[][] rejected;
    private final int[] limits;
    private final RandomGenerator random;

    Neighbors(RoadGrid grid, RoadSearch search, RandomGenerator random) {
        this.grid = grid;
        this.search = search;
        this.random = random;
        int count = grid.castles.size();
        links = new Link[count][count];
        rejected = new boolean[count][count];
        limits = new int[count];
    }

    void reject(Link link) {
        rejected[link.from()][link.to()] = true;
        rejected[link.to()][link.from()] = true;
    }

    // Нулевая группа означает свободные замки. Для трактов рассматриваем все разные сети.
    Link nearest(int[] groups, int group, Network network) {
        int limit = 48;
        while (true) {
            Link best = null;
            boolean more = false;
            for (int i = 0; i < groups.length; i++) {
                if (source(groups[i], group, network)) {
                    if (limits[i] < limit) {
                        expand(i, limit);
                    }
                    more |= limits[i] != Integer.MAX_VALUE;
                    best = choose(i, groups, network, best);
                }
            }
            if (!more || within(best, limit)) {
                return best;
            }
            limit *= 2;
        }
    }

    private boolean within(Link link, int limit) {
        return link != null && link.cost() <= limit;
    }

    private boolean source(int membership, int group, Network network) {
        return network == null ? membership == group : membership != 0;
    }

    private void expand(int from, int limit) {
        limits[from] = search.scan(from, limit, true) ? limit : Integer.MAX_VALUE;
        Paths paths = search.paths;
        for (int to = 0; to < links.length; to++) {
            if (from != to && links[from][to] == null) {
                int end = paths.best(grid.rings[to]);
                if (end >= 0 && paths.cost(end) <= limit) {
                    long draw = random.nextLong();
                    links[from][to] = new Link(from, to, paths.cost(end), paths.length(end), 0, draw);
                    links[to][from] = new Link(to, from, paths.cost(end), paths.length(end), 0, draw);
                }
            }
        }
    }

    private Link choose(int from, int[] groups, Network network, Link best) {
        Link result = best;
        for (Link link : links[from]) {
            if (link == null || rejected[from][link.to()]) {
                continue;
            }
            int target = groups[link.to()];
            if (network == null && target == 0) {
                result = cheaper(link, result);
            } else if (network != null && target > 0 && network.separate(groups[from], target)) {
                int used = network.connected(groups[from]) + network.connected(target);
                var trunk = new Link(from, link.to(), link.cost(), link.length(), used, link.draw());
                result = cheaper(trunk, result);
            }
        }
        return result;
    }

    private Link cheaper(Link link, Link current) {
        return current == null || link.better(current) ? link : current;
    }
}
