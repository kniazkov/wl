package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainTerrainTest {
    @Test
    void pinnedMasksHaveOnlyCardinalSaddlesAndStableIndependentQueries() {
        for (var fixture : MountainOracleFixtures.cases()) {
            var map = new WorldMapBuilder(64);
            int expected = 0;
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 16; x++) {
                    if (fixture.rock(x, y)) {
                        map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                        expected++;
                    }
                }
            }
            var geometry = new LandscapeGeometry(map.build());
            var first = new MountainTerrain(geometry, List.of());
            var second = new MountainTerrain(geometry, List.of());
            assertEquals(expected, first.peakCount());
            assertEquals(fixture.count(), first.cones().size());
            assertEquals(first.cones(), second.cones());
            compareIndex(first, second);
        }
    }

    private static void compareIndex(MountainTerrain first, MountainTerrain second) {
        for (int y = -72; y < 468; y += 23) {
            for (int x = -72; x < 684; x += 29) {
                var ids = candidates(first, x, y);
                assertEquals(brute(first, x, y), ids);
            }
        }
        for (int y = 450; y >= -72; y -= 27) {
            for (int x = 680; x >= -72; x -= 21) {
                assertEquals(candidates(first, x, y), candidates(second, x, y));
            }
        }
    }

    private static List<Integer> candidates(MountainTerrain field, double x, double y) {
        var ids = new ArrayList<Integer>();
        field.candidates(x, y, ids::add);
        return ids;
    }

    private static List<Integer> brute(MountainTerrain terrain, double x, double y) {
        var ids = new ArrayList<Integer>();
        int column = cell(x);
        int row = cell(y);
        for (int i = 0; i < terrain.cones().size(); i++) {
            var cone = terrain.cones().get(i);
            double r = cone.support();
            if (cell(cone.x() - r) <= column && column <= cell(cone.x() + r)
                    && cell(cone.y() - r) <= row && row <= cell(cone.y() + r)) {
                ids.add(i);
            }
        }
        return ids;
    }

    private static int cell(double coordinate) {
        return (int) Math.floor(coordinate / 36);
    }

    @Test
    void oneCellPassDiagonalAndUnrelatedMountainsDoNotChangeLocalPeaks() {
        var map = new WorldMapBuilder(64).terrain(new Cell(0, 0), Terrain.MOUNTAINS)
                .terrain(new Cell(1, 0), Terrain.MOUNTAINS).terrain(new Cell(3, 0), Terrain.MOUNTAINS)
                .terrain(new Cell(3, 1), Terrain.MOUNTAINS).terrain(new Cell(2, 2), Terrain.MOUNTAINS);
        var first = new MountainTerrain(new LandscapeGeometry(map.build()), List.of());
        assertEquals(5, first.peakCount());
        assertEquals(2, first.saddleCount());
        var extended = new MountainTerrain(new LandscapeGeometry(
                map.terrain(new Cell(63, 63), Terrain.MOUNTAINS).build()), List.of());
        assertEquals(first.cones().subList(0, 40), extended.cones().subList(0, 40));
        assertEquals(first.cones().subList(40, 42), extended.cones().subList(48, 50));
        assertTrue(first.cones().stream().anyMatch(c -> c.y() - c.support() < 0));
        assertTrue(!candidates(first, -1, -1).isEmpty());
        assertTrue(candidates(first, -1000, -1000).isEmpty());
    }

    @Test
    void denseWorldHasStrictSupportAndMemoryBoundsAtEverySize() {
        for (int size : List.of(64, 128, 256)) {
            var map = new WorldMapBuilder(size);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                }
            }
            var field = new MountainTerrain(new LandscapeGeometry(map.build()), List.of());
            assertEquals(size * size, field.peakCount());
            assertEquals(2 * size * (size - 1), field.saddleCount());
            assertTrue(field.maxHeight() > 29 && field.maxHeight() <= MountainCone.MAX_HEIGHT);
            assertTrue(field.cones().stream().allMatch(c -> c.support() <= 1.4 * MountainCone.MAX_RADIUS));
            assertTrue(field.indexedReferences() <= 16L * field.cones().size());
            assertTrue(field.maxBucketSize() <= 490);
            assertTrue(field.payloadBytes() <= 80L * 1024 * 1024);
        }
    }

    @Test
    void flatAndCancelledConstruction() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var flat = new MountainTerrain(geometry, List.of());
        assertEquals(0, flat.maxHeight());
        assertEquals(List.of(), flat.cones());
        assertTrue(candidates(flat, 3, 4).isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> flat.cones().add(null));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> new MountainTerrain(geometry, List.of()));
        } finally {
            Thread.interrupted();
        }
    }
}
