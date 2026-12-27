package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Источник визуальной географии не зависит от реализации карты и порядка запросов. */
final class LandscapeGeometryTest {
    @Test
    void allMapSizesAndLayersAreCopiedExactlyWithFourCastleAliases() {
        for (int size : List.of(64, 128, 256)) {
            var map = SceneFixtures.builder(size).build();
            var plain = SceneFixtures.simple(SceneFixtures.builder(size).build());
            assertTrue(map.indexedGeometry().isPresent());
            assertTrue(plain.indexedGeometry().isEmpty());
            var geometry = new LandscapeGeometry(map);
            var copy = new LandscapeGeometry(plain);
            assertEquals(geometry.fingerprint(), copy.fingerprint());
            assertEquals(4L * size * size, geometry.cellBytes());
            assertEquals(size, geometry.size());
            checkAll(map, geometry, copy);
            var castle = geometry.objectAt(SceneFixtures.CASTLE).orElseThrow();
            for (int y = 0; y < 2; y++) {
                for (int x = 0; x < 2; x++) {
                    assertEquals(castle, geometry.objectAt(new Cell(SceneFixtures.CASTLE.x() + x,
                            SceneFixtures.CASTLE.y() + y)).orElseThrow());
                }
            }
            assertEquals(Terrain.FOREST, geometry.terrain(SceneFixtures.FOREST));
            assertEquals(Terrain.RIVER, geometry.terrain(SceneFixtures.BRIDGE));
            assertTrue(geometry.hasRoad(SceneFixtures.BRIDGE));
            assertTrue(geometry.hasBridge(SceneFixtures.BRIDGE));
            assertFalse(geometry.hasBridge(new Cell(14, 15)));
            assertFalse(geometry.hasRoad(new Cell(15, 16)));
        }
    }

    private static void checkAll(WorldMap map, LandscapeGeometry geometry, LandscapeGeometry copy) {
        var seen = EnumSet.noneOf(Terrain.class);
        long[] variations = new long[map.size() * map.size()];
        for (int index = 0; index < variations.length; index++) {
            var cell = new Cell(index % map.size(), index / map.size());
            seen.add(geometry.terrain(cell));
            assertEquals(map.terrain(cell), geometry.terrain(cell));
            assertEquals(map.hasRoad(cell), geometry.hasRoad(cell));
            assertEquals(map.hasBridge(cell), geometry.hasBridge(cell));
            assertEquals(map.objectAt(cell), geometry.objectAt(cell));
            variations[index] = geometry.variation(cell, FigureLayer.FOREST, 2, 7);
            for (var direction : Direction.values()) {
                var next = cell.step(direction);
                assertEquals(map.contains(next) ? Optional.of(next) : Optional.empty(),
                        geometry.neighbor(cell, direction));
            }
        }
        assertEquals(EnumSet.allOf(Terrain.class), seen);
        for (int index = variations.length - 1; index >= 0; index--) {
            var cell = new Cell(index % map.size(), index / map.size());
            assertEquals(geometry.terrain(cell), copy.terrain(cell));
            assertEquals(geometry.objectAt(cell), copy.objectAt(cell));
            assertEquals(variations[index], copy.variation(cell, FigureLayer.FOREST, 2, 7));
        }
    }

    @Test
    void differentGeographyAndKindsChangeStableVariationsAndBuilderCannotMutateSnapshot() {
        var builder = SceneFixtures.builder(64);
        var original = new LandscapeGeometry(builder.build());
        var cell = new Cell(63, 63);
        var changed = new LandscapeGeometry(builder.terrain(cell, Terrain.WATER).build());
        assertEquals(Terrain.PLAIN, original.terrain(cell));
        assertEquals(Terrain.WATER, changed.terrain(cell));
        assertNotEquals(original.fingerprint(), changed.fingerprint());
        var value = original.variation(cell, FigureLayer.FOREST, 3, 5);
        assertNotEquals(value, changed.variation(cell, FigureLayer.FOREST, 3, 5));
        assertNotEquals(value, original.variation(cell, FigureLayer.MEADOW, 3, 5));
        assertNotEquals(value, original.variation(cell, FigureLayer.FOREST, 4, 5));
        assertNotEquals(value, original.variation(cell, FigureLayer.FOREST, 3, 6));
        assertEquals(value, new LandscapeGeometry(SceneFixtures.builder(64).build())
                .variation(cell, FigureLayer.FOREST, 3, 5));
        var outside = new Cell(64, 0);
        assertFalse(original.contains(outside));
        assertThrows(IndexOutOfBoundsException.class, () -> original.terrain(outside));
        assertThrows(IndexOutOfBoundsException.class, () -> original.neighbor(outside, Direction.WEST));
        assertThrows(IllegalArgumentException.class, () -> original.variation(cell, FigureLayer.FOREST, -1, 0));
    }
}
