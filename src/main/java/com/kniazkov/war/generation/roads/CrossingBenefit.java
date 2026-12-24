package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import java.util.Arrays;

/** Сравнивает лучший подход к одним и тем же стенам по суше и с одной переправой. */
final class CrossingBenefit {
    private final RoadGrid grid;
    private final Paths paths;
    private final Passage passage;
    private final int[] before;

    CrossingBenefit(RoadGrid grid) {
        this.grid = grid;
        paths = new Paths(grid.ground.length);
        passage = new Passage(grid);
        before = new int[grid.castles.size()];
    }

    boolean useful(Cell origin) {
        var exits = grid.map.shipExits(origin);
        if (exits.isEmpty()) {
            return false;
        }
        paths.clear();
        for (int tile : grid.square(origin)) {
            paths.offer(tile, -1, 0, 0);
        }
        walk();
        Arrays.setAll(before, i -> approach(grid.rings[i]));
        passage.sail(exits, paths);
        passage.unload(paths);
        walk();
        for (int i = 0; i < before.length; i++) {
            if (!grid.castles.get(i).origin().equals(origin) && improved(i)) {
                return true;
            }
        }
        return false;
    }

    private boolean improved(int index) {
        int[] ring = grid.rings[index];
        if (approach(ring) < before[index]) {
            return true;
        }
        // Даже если высадка невозможна, с воды можно штурмовать прежде недоступный город.
        return before[index] == Integer.MAX_VALUE
                && Arrays.stream(ring).anyMatch(tile -> passage.time(tile) != Integer.MAX_VALUE);
    }

    private int approach(int[] ring) {
        int best = paths.best(ring);
        return best < 0 ? Integer.MAX_VALUE : paths.cost(best);
    }

    private void walk() {
        int tile = paths.take();
        while (tile >= 0) {
            for (int step : grid.steps) {
                int next = tile + step;
                int price = grid.ground[next];
                if (price > 0) {
                    int time = Passage.pay(paths.cost(tile), price);
                    if (time < paths.cost(next)) {
                        paths.offer(next, tile, time, 0);
                    }
                }
            }
            tile = paths.take();
        }
    }
}
