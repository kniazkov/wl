package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Полезная нагрузка ограничена числом клеток, а не размером полноэкранного растра. */
final class RiverMemoryTest {
    @Test
    void denseCheckerAndLongTurnsAllWorldSizesHaveBoundedPayload() {
        for (int size : new int[]{64, 128, 256}) {
            for (int mode = 0; mode < 3; mode++) {
                var geometry = geography(size, mode);
                var river = new RiverGeometry(new RiverTopology(geometry));
                long max = (long) size * size * (5 + RiverStrokes.MAX_SEGMENTS * RiverStrokes.STRIDE * Float.BYTES);
                assertTrue(river.bytes() <= max);
                assertTrue(max < 32L * 1024 * 1024);
                assertTrue(river.topology().hasRiver());
            }
        }
    }

    @Test
    void interruptedPreparationTerminatesWithoutLosingInterrupt() {
        var geography = geography(64, 0);
        var topology = new RiverTopology(geography);
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> new RiverTopology(geography));
            assertTrue(Thread.currentThread().isInterrupted());
            assertThrows(CancellationException.class, () -> new RiverGeometry(topology));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    static LandscapeGeometry geography(int size, int mode) {
        var b = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (mode == 0 || mode == 1 && (x + y) % 2 == 0 || mode == 2 && (y % 2 == 0 || x % 4 == 0)) {
                    b.terrain(new Cell(x, y), Terrain.RIVER);
                }
            }
        }
        return new LandscapeGeometry(b.build());
    }
}
