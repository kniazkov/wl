package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Random;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Топология открытой воды отделена от движения, русел и будущего сглаживания. */
class WaterTopologyTest {
    @Test
    void lakeAndIslandHaveClosedOppositeBoundariesAndSingleWaterBody() {
        var builder = new WorldMapBuilder(64);
        for (int y = 10; y <= 14; y++) {
            for (int x = 10; x <= 14; x++) {
                if (x != 12 || y != 12) {
                    builder.terrain(new Cell(x, y), Terrain.WATER);
                }
            }
        }
        var topology = check(builder.build());
        assertEquals(List.of(new WaterBody(new Cell(10, 10), 24, false)), topology.bodies());
        assertEquals(List.of(20, 4), topology.contours().stream().map(WaterContour::count).toList());
        assertTrue(topology.contours().stream().allMatch(WaterContour::closed));
        assertEquals(24, topology.shoreCount());
        assertEquals(0, topology.mouthCount());
        assertTrue(topology.body(new Cell(12, 12)).isEmpty());
    }

    @Test
    void oneCellChannelRetainsBothBanksAndAnOpenChainAtTheRealWorldEdge() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(16, y), Terrain.WATER);
        }
        var topology = check(builder.build());
        assertEquals(List.of(new WaterBody(new Cell(16, 0), 64, true)), topology.bodies());
        assertEquals(128, topology.shoreCount());
        assertEquals(List.of(64, 64), topology.contours().stream().map(WaterContour::count).toList());
        assertTrue(topology.contours().stream().noneMatch(WaterContour::closed));
        assertEquals(Terrain.WATER, topology.clampedTerrain(16, -1));
        assertEquals(Terrain.WATER, topology.clampedTerrain(16, 64));
        assertEquals(2, topology.interfaces(new WorldBounds(16, 15.2, 17, 15.8)).size());
    }

    @Test
    void diagonallyTouchingWaterHasDistinctCardinalBodiesAndNoFalseBridge() {
        var a = new Cell(15, 15);
        var b = new Cell(16, 16);
        var map = new WorldMapBuilder(64).terrain(a, Terrain.WATER).terrain(b, Terrain.WATER).build();
        var topology = check(map);
        assertEquals(List.of(new WaterBody(a, 1, false), new WaterBody(b, 1, false)), topology.bodies());
        assertEquals(List.of(4, 4), topology.contours().stream().map(WaterContour::count).toList());
        assertNotEquals(topology.body(a), topology.body(b));
        assertTrue(topology.contours().stream().allMatch(WaterContour::closed));
        // Восьмисвязная игра по-прежнему видит оба судоходных центра.
        assertEquals(1, MovementProfile.SHIP.entryCost(map, a).orElseThrow());
        assertEquals(1, MovementProfile.SHIP.entryCost(map, b).orElseThrow());
        var dry = new Cell(16, 15);
        assertEquals(Terrain.PLAIN, map.terrain(dry));
        assertFalse(map.waterway(dry));
        assertFalse(map.hasBridge(a));
        assertFalse(map.hasBridge(b));
        assertEquals(4, topology.interfaces(new WorldBounds(15.9, 15.9, 16.1, 16.1)).size());
    }

    @Test
    void realMouthAndRiverBridgeRemainDifferentFromOpenWaterAndCastleOutlet() {
        var sea = new Cell(3, 2);
        var river = new Cell(4, 2);
        var castle = new Cell(1, 1);
        var map = new WorldMapBuilder(64).terrain(sea, Terrain.WATER)
                .terrain(river, Terrain.RIVER).bridge(river)
                .place(new MapObject(MapObject.Type.CASTLE, castle)).shipOutlet(castle, sea).build();
        var exits = map.shipExits(castle);
        assertTrue(exits.contains(sea));
        var topology = check(map);
        assertEquals(3, topology.shoreCount());
        assertEquals(1, topology.mouthCount());
        var mouth = topology.contours().getFirst().interfaces().stream().filter(WaterInterface::mouth).toList();
        assertEquals(List.of(new WaterInterface(sea, WaterSide.EAST, Terrain.RIVER)), mouth);
        assertTrue(topology.body(river).isEmpty());
        assertTrue(map.waterway(sea));
        assertTrue(map.waterway(river));
        assertTrue(map.hasBridge(river));
        assertFalse(map.hasBridge(sea));
        assertEquals(exits, map.shipExits(castle));
        assertEquals(1, MovementProfile.SHIP.entryCost(map, river).orElseThrow());
        assertTrue(MovementProfile.LAND.entryCost(map, sea).isEmpty());
    }

    @Test
    void emptyWaterRiverOnlyAndEntireSeaHaveNoArtificialExteriorInterface() {
        var river = new Cell(8, 8);
        var dry = check(new WorldMapBuilder(64).terrain(river, Terrain.RIVER).build());
        assertFalse(dry.hasWater());
        assertTrue(dry.contours().isEmpty());
        assertEquals(Terrain.RIVER, dry.clampedTerrain(8, 8));
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                builder.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var sea = check(builder.build());
        assertTrue(sea.hasWater());
        assertEquals(List.of(new WaterBody(new Cell(0, 0), 4096, true)), sea.bodies());
        assertTrue(sea.contours().isEmpty());
        assertEquals(0, sea.shoreCount());
        assertEquals(0, sea.mouthCount());
        assertEquals(Terrain.WATER, sea.clampedTerrain(Integer.MIN_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void everyCornerMaskAndRandomTerrainMatchesIndependentOracleAndSplitQueries() {
        for (int mask = 0; mask < 16; mask++) {
            var builder = new WorldMapBuilder(64);
            for (int bit = 0; bit < 4; bit++) {
                if ((mask & 1 << bit) != 0) {
                    builder.terrain(new Cell(15 + (bit & 1), 15 + (bit >>> 1)), Terrain.WATER);
                }
            }
            check(builder.build());
        }
        for (int seed = 0; seed < 12; seed++) {
            var random = new Random(seed);
            var builder = new WorldMapBuilder(64);
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    builder.terrain(new Cell(x, y), Terrain.values()[random.nextInt(Terrain.values().length)]);
                }
            }
            check(builder.build());
        }
    }

    @Test
    void pinnedSeaLakeAndIslandsPreserveAllFourMaterialNeighbors() {
        // Карты 16x10 взяты из water.html (a0bdbe2); в настоящем квадратном
        // мире продолжены ближайшие клетки, как в исходном terrainAt().
        String[][] charts = {
            {"......hhhmmhh...", "..f...hhhhhh..ff", ".......hhhh..fff", ".....hhhmmhh.fff",
                "....hhhmmmmfffff", "..~~hhhmmmm~~fff", "~~~~~hhmmm~~~~ff", "~~~~~~~mm~~~~~~~",
                "~~~~~~~~~~~~~~~~", "~~~~~~~~~~~~~~~~"},
            {"..ff...........h", ".fff......hh..hh", "..ff...hhhmmmhhh", "hh...~~~~~hmmmhh",
                "hhh.~~~~~~~hmmhh", "hh.~~~~~~~~~hhff", "hh..~~..~~~~~fff", "...ff...~~~~fff.",
                "..ffff.hh..ffff.", "....f..hhh..ff.."},
            {"~~~~~~~~~~~~~~~~", "~~~~~ff~~~~~~~~~", "~~~.ffffhh~~~~~~", "~~..~ffhhmm~~~.~",
                "~~...hhhmmm~~~~~", "~~~..hhmmhh~~~~~", "~~~~..hhhff.~~ff", "~f~~~...fff~~~ff",
                "~~~~~~~..~~~~~~~", "~~~~~~~~~~~~~~~~"}
        };
        for (int mode = 0; mode < charts.length; mode++) {
            var topology = check(pinned(charts[mode]));
            assertEquals(mode != 1, topology.bodies().stream().anyMatch(WaterBody::touchesEdge));
            // У озера горы отделены соседними холмами. Они повлияют на
            // будущую взвешенную окраску, но не являются общей стороной.
            var neighbors = mode == 1 ? Set.of(Terrain.PLAIN, Terrain.HILLS, Terrain.FOREST)
                    : Set.of(Terrain.PLAIN, Terrain.HILLS, Terrain.MOUNTAINS, Terrain.FOREST);
            assertEquals(neighbors, topology.interfaces(new WorldBounds(0, 0, 16, 10)).stream()
                            .map(WaterInterface::neighbor).collect(Collectors.toSet()));
            assertEquals(0, topology.mouthCount());
        }
    }

    private static WorldMap pinned(String[] rows) {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                var terrain = switch (rows[Math.min(y, 9)].charAt(Math.min(x, 15))) {
                    case '~' -> Terrain.WATER;
                    case 'f' -> Terrain.FOREST;
                    case 'm' -> Terrain.MOUNTAINS;
                    case 'h' -> Terrain.HILLS;
                    default -> Terrain.PLAIN;
                };
                builder.terrain(new Cell(x, y), terrain);
            }
        }
        return builder.build();
    }

    @Test
    void denseWorstCaseAllSizesIsImmutableAndCancellationDoesNotPublishPartialTopology() {
        for (int size : List.of(64, 128, 256)) {
            var builder = new WorldMapBuilder(size);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    if ((x + y) % 2 == 0) {
                        builder.terrain(new Cell(x, y), Terrain.WATER);
                    }
                }
            }
            var topology = check(builder.build());
            assertEquals(size * size / 2, topology.bodies().size());
            assertEquals(2 * size * (size - 1), topology.shoreCount());
            assertEquals(size * size / 2, topology.contours().size());
            assertThrows(UnsupportedOperationException.class, () -> topology.contours().clear());
            assertThrows(UnsupportedOperationException.class, () -> topology.bodies().clear());
            assertThrows(UnsupportedOperationException.class,
                    () -> topology.contours().getFirst().interfaces().clear());
        }
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> new WaterTopology(geometry));
        } finally {
            Thread.interrupted();
        }
    }

    static WaterTopology check(WorldMap map) {
        var geometry = new LandscapeGeometry(map);
        var topology = new WaterTopology(geometry);
        assertSame(geometry, topology.geography());
        var all = WaterTopologyOracle.edges(map);
        assertEquals(all.stream().filter(edge -> !edge.mouth()).count(), topology.shoreCount());
        assertEquals(all.stream().filter(WaterInterface::mouth).count(), topology.mouthCount());
        assertEquals(all, topology.interfaces(new WorldBounds(0, 0, map.size(), map.size())));
        WaterTopologyOracle.checkContours(map, topology, all);
        WaterTopologyOracle.checkBodies(map, topology);
        for (var area : List.of(new WorldBounds(0, 0, 16, 16), new WorldBounds(16, 16, 32, 32),
                new WorldBounds(15.8, 15.8, 16.2, 16.2), new WorldBounds(-5, -5, .5, .5),
                new WorldBounds(-7, -6, -4, -2), new WorldBounds(0, 0, 0, 1),
                new WorldBounds(0, 62.7, 64, 64.2))) {
            assertEquals(WaterTopologyOracle.region(all, area), topology.interfaces(area));
        }
        assertEquals(new WaterTopology(geometry).contours().stream().map(WaterContour::interfaces).toList(),
                topology.contours().stream().map(WaterContour::interfaces).toList());
        return topology;
    }
}
