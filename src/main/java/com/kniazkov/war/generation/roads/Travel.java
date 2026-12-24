package com.kniazkov.war.generation.roads;

/** Проверка пути по текущей карте. Дороги и мосты снижают цену входа для пехоты и летающих воинов. */
final class Travel {
    private final RoadGrid grid;
    private final Paths paths;
    private final int[] queue;
    private final int[] visited;
    private int search;

    Travel(RoadGrid grid) {
        this.grid = grid;
        paths = new Paths(grid.ground.length);
        queue = new int[grid.ground.length];
        visited = new int[grid.ground.length];
    }

    // При проверке блокады достаточно найти любой обход, даже если он очень дорог.
    boolean bypass(int from, int to, int blocked) {
        search++;
        int count = 1;
        queue[0] = from;
        visited[from] = search;
        visited[blocked] = search;
        for (int i = 0; i < count; i++) {
            int tile = queue[i];
            for (int step : grid.steps) {
                int next = tile + step;
                if (visited[next] != search && (grid.ground[next] > 0 || grid.roads[next])) {
                    if (next == to) {
                        return true;
                    }
                    visited[next] = search;
                    queue[count++] = next;
                }
            }
        }
        return false;
    }

    // После безуспешного поиска обхода посещена вся область с одной стороны прохода.
    boolean covers(int[] ring) {
        boolean any = false;
        for (int tile : ring) {
            if (grid.building[tile] > 0) {
                if (visited[tile] != search) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    // Считаем стоимость всего пути без сгорания остатка для сравнения обходов перевала.
    int cost(int from, int to, int[] prices, int blocked) {
        paths.clear();
        paths.offer(from, -1, 0, 0);
        int tile = paths.take();
        while (tile >= 0 && tile != to) {
            for (int step : grid.steps) {
                int next = tile + step;
                if (next != blocked) {
                    advance(tile, next, prices, 0);
                }
            }
            tile = paths.take();
        }
        return paths.cost(to);
    }

    // Биты означают замки, к стенам которых можно подойти за два раунда.
    int nearby(int[] sources, int[][] targets, int[] prices, int points) {
        explore(sources, prices, points, points * 2);
        int mask = 0;
        for (int i = 0; i < targets.length; i++) {
            int best = paths.best(targets[i]);
            if (best >= 0 && paths.cost(best) <= points * 2) {
                mask |= 1 << i;
            }
        }
        return mask;
    }

    // Полёт даёт нижнюю границу для любого стартового гарнизона. Из 12 очков оставляем два на поединок.
    boolean earlyRuins(int[] sources) {
        return explore(sources, grid.flight, 12, 10);
    }

    private boolean explore(int[] sources, int[] prices, int points, int limit) {
        paths.clear();
        for (int source : sources) {
            paths.offer(source, -1, 0, 0);
        }
        boolean near = false;
        int tile = paths.take();
        while (tile >= 0 && paths.cost(tile) <= limit) {
            near |= grid.besideRuins[tile];
            for (int step : grid.steps) {
                advance(tile, tile + step, prices, points);
            }
            tile = paths.take();
        }
        return near;
    }

    private void advance(int tile, int next, int[] prices, int points) {
        int step = grid.roads[next] ? 1 : prices[next];
        if (step > 0) {
            int cost = paths.cost(tile);
            if (points > 0) {
                int left = points - cost % points;
                if (left < step) {
                    cost += left;
                }
            }
            if (cost + step < paths.cost(next)) {
                paths.offer(next, tile, cost + step, 0);
            }
        }
    }
}
