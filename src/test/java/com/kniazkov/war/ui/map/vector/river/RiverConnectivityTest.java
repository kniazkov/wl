package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.ArrayDeque;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимая проверка связности единой водной области на сетке отсчётов. */
final class RiverConnectivityTest {
    private static final int STEP = 3;
    private static final int WIDTH = 16 * 36 / STEP;
    private static final int HEIGHT = 10 * 36 / STEP;

    @Test
    void everyPrototypeCenterAndMouthReachableThroughPositiveField() {
        for (int mode = 0; mode < 3; mode++) {
            var map = RiverCases.reference(mode);
            var river = RiverCases.geometry(map);
            var wet = new boolean[WIDTH * HEIGHT];
            int start = -1;
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    int k = y * WIDTH + x;
                    wet[k] = river.sample(x * STEP, y * STEP).wet();
                    if (wet[k] && start < 0 && map.terrain(new Cell(x / 12, y / 12)) == Terrain.RIVER) {
                        start = k;
                    }
                }
            }
            assertTrue(start >= 0);
            var reached = flood(wet, start);
            verify(map, river, reached);
        }
    }

    private static void verify(WorldMap map, RiverGeometry river, boolean[] reached) {
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                var cell = new Cell(x, y);
                if (map.terrain(cell) == Terrain.RIVER) {
                    assertTrue(reached[(y * 12 + 6) * WIDTH + x * 12 + 6], () -> "Изолирована " + cell);
                }
                for (var direction : river.topology().mouths(cell)) {
                    int u = x * 12 + 6 + direction.dx() * 7;
                    int v = y * 12 + 6 + direction.dy() * 7;
                    assertTrue(reached[v * WIDTH + u], () -> "Изолировано устье " + cell);
                }
            }
        }
    }

    private static boolean[] flood(boolean[] wet, int start) {
        var reached = new boolean[wet.length];
        var queue = new ArrayDeque<Integer>();
        queue.add(start);
        reached[start] = true;
        while (!queue.isEmpty()) {
            int k = queue.remove();
            for (var d : RiverTopology.CARDINAL) {
                int x = k % WIDTH + d.dx();
                int y = k / WIDTH + d.dy();
                if (x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT) {
                    int next = y * WIDTH + x;
                    if (wet[next] && !reached[next]) {
                        reached[next] = true;
                        queue.add(next);
                    }
                }
            }
        }
        return reached;
    }
}
