package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.placement.Buildings.Site;
import com.kniazkov.war.generation.placement.PlacementResult.Reason;
import com.kniazkov.war.generation.placement.PlacementResult.Shortage;
import com.kniazkov.war.generation.terrain.ObjectCounts;
import com.kniazkov.war.generation.terrain.TerrainResult;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ручные карты с узким выбором клеток для особых объектов. */
final class SpecialSitesTest {
    private final Cell first = new Cell(5, 5);
    private final Cell second = new Cell(19, 21);

    @Test
    void onlyLibrarySiteSurvivesAnOtherwiseBetterTempleChoice() {
        var board = board(new WorldMapBuilder(64));
        var places = new Buildings(board);
        places.offer(new Site(board.index(first), 60, 40));
        places.offer(new Site(board.index(second), 10, -1));
        assertTrue(places.place(1, 1).isEmpty());
        var map = board.snapshot();
        assertEquals(Type.LIBRARY, map.objectAt(first).orElseThrow().type());
        assertEquals(Type.TEMPLE, map.objectAt(second).orElseThrow().type());
    }

    @Test
    void soleSharedSiteGoesToTempleWithExplanationForMissingLibrary() {
        var board = board(new WorldMapBuilder(64));
        var places = new Buildings(board);
        places.offer(new Site(board.index(first), 10, 40));
        assertEquals(List.of(new Shortage(Type.LIBRARY, 1, Reason.SHARED_SITES)), places.place(1, 1));
        assertEquals(Type.TEMPLE, board.snapshot().objectAt(first).orElseThrow().type());
    }

    @Test
    void inaccessibleBuildingsAreReportedSeparately() {
        var board = board(new WorldMapBuilder(64));
        var places = new Buildings(board);
        places.survey(new Access(board, 0));
        assertEquals(List.of(new Shortage(Type.TEMPLE, 2, Reason.NO_ACCESS),
                new Shortage(Type.LIBRARY, 1, Reason.NO_ACCESS)), places.place(2, 1));
    }

    @Test
    void islandWithLandingAndWithoutCastleCanHoldLibrary() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(10, y), Terrain.WATER);
            builder.terrain(new Cell(14, y), Terrain.WATER);
        }
        for (int x = 10; x <= 14; x++) {
            builder.terrain(new Cell(x, 1), Terrain.WATER);
        }
        var board = board(builder);
        board.place(board.index(new Cell(8, 12)), Type.CASTLE);
        board.place(board.index(new Cell(15, 12)), Type.CASTLE);
        int coast = board.index(new Cell(11, 10));
        var access = new Access(board, board.waters[board.index(new Cell(10, 12))]);
        assertFalse(access.onFoot(coast));
        assertTrue(access.accessible(coast));
        assertFalse(new Access(board, 0).accessible(coast));
        var places = new Buildings(board);
        places.survey(access);
        assertTrue(places.place(1, 1).isEmpty());
        var map = board.snapshot();
        assertTrue(access.onFoot(board.index(map.objects(Type.TEMPLE).getFirst().origin())));
        assertFalse(access.onFoot(board.index(map.objects(Type.LIBRARY).getFirst().origin())));
    }

    @Test
    void aTempleCostsTwoEvenInTheForestAndUnusedPointsExpire() {
        var builder = mountains();
        for (int x = 0; x < 2; x++) {
            builder.terrain(new Cell(x, 0), Terrain.PLAIN);
            builder.terrain(new Cell(x, 1), Terrain.PLAIN);
        }
        builder.terrain(new Cell(2, 1), Terrain.FOREST);
        builder.terrain(new Cell(3, 1), Terrain.HILLS);
        builder.terrain(new Cell(4, 1), Terrain.FOREST);
        builder.terrain(new Cell(5, 1), Terrain.FOREST);
        var board = board(builder);
        board.place(board.index(new Cell(0, 0)), Type.CASTLE);
        var access = new Access(board, 0);
        assertEquals(12, access.visit(board.index(new Cell(4, 1))));
        assertEquals(20, access.visit(board.index(new Cell(5, 1))));
    }

    @Test
    void firstRoundUsesNearestOfAllFourCastleCellsAndDiagonalFlight() {
        var board = board(new WorldMapBuilder(64));
        int start = board.index(first);
        board.place(start, Type.CASTLE);
        board.starts.add(start);
        int near = board.index(new Cell(12, 12));
        int far = board.index(new Cell(13, 13));
        for (int i = 0; i < board.reserved.length; i++) {
            board.reserved[i] = i != near && i != far;
        }
        var ruins = new Ruins(board, new Access(board, 0));
        assertTrue(ruins.place(1));
        assertTrue(board.snapshot().objectAt(board.cell(near)).isEmpty());
        assertEquals(Type.RUINS, board.snapshot().objectAt(board.cell(far)).orElseThrow().type());
    }

    @Test
    void guardedRuinsCannotCloseTheOnlyPassBetweenCastles() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            if (y != 31) {
                builder.terrain(new Cell(31, y), Terrain.MOUNTAINS);
            }
        }
        var board = board(builder);
        board.place(board.index(first), Type.CASTLE);
        board.place(board.index(new Cell(44, 31)), Type.CASTLE);
        int pass = board.index(new Cell(31, 31));
        for (int i = 0; i < board.reserved.length; i++) {
            board.reserved[i] = i != pass;
        }
        assertFalse(new Ruins(board, new Access(board, 0)).place(1));
        assertTrue(board.free(pass));
    }

    @Test
    void fiveEligibleSmallIslandsReceiveAtMostFourNeutralPorts() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 50; x < 64; x++) {
                builder.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        for (int i = 0; i < 5; i++) {
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    builder.terrain(new Cell(55 + x, 3 + i * 12 + y), Terrain.PLAIN);
                }
            }
        }
        var board = board(builder);
        var castles = new Castles(board, Geography.MAINLAND);
        assertTrue(castles.place(8));
        assertEquals(12, castles.counts().getFirst());
        assertEquals(4, castles.counts().stream().filter(n -> n == 1).count());
        assertTrue(board.starts.stream().allMatch(i -> board.cell(i).x() < 50));
        var map = board.snapshot();
        for (var castle : map.objects(Type.CASTLE)) {
            if (castle.origin().x() >= 50) {
                assertFalse(map.shipExits(castle.origin()).isEmpty());
            }
        }
    }

    @Test
    void mountainRangeDividesWalkableLandButNotTheIsland() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 15; x < 19; x++) {
                builder.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        var board = board(builder);
        var castles = new Castles(board, Geography.MAINLAND);
        assertTrue(castles.place(4));
        assertEquals(List.of(16), castles.counts());
        assertEquals(4, board.castles.stream().map(board::cell).filter(c -> c.x() < 15).count());
        assertEquals(12, board.castles.stream().map(board::cell).filter(c -> c.x() >= 19).count());
        assertEquals(1, board.starts.stream().map(board::cell).filter(c -> c.x() < 15).count());
        assertEquals(3, board.starts.stream().map(board::cell).filter(c -> c.x() >= 19).count());
    }

    @Test
    void onlyHarborOfSmallIslandSurvivesRoundingInFavorOfItsInterior() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(3, y), Terrain.MOUNTAINS);
            builder.terrain(new Cell(6, y), Terrain.WATER);
        }
        var board = board(builder);
        var castles = new Castles(board, Geography.MAINLAND);
        assertTrue(castles.place(2));
        assertEquals(List.of(1, 15), castles.counts());
        var port = board.castles.stream().map(board::cell).filter(c -> c.x() < 6).findFirst().orElseThrow();
        assertEquals(4, port.x());
        assertFalse(board.starts.contains(board.index(port)));
        assertFalse(board.snapshot().shipExits(port).isEmpty());
    }

    @Test
    void noCastleMayReplaceAFullMountainRange() {
        var board = board(mountains());
        assertFalse(new Castles(board, Geography.MAINLAND).place(2));
        assertTrue(board.snapshot().objects(Type.CASTLE).isEmpty());
    }

    private WorldMapBuilder mountains() {
        var builder = new WorldMapBuilder(64);
        for (int i = 0; i < 4096; i++) {
            builder.terrain(new Cell(i % 64, i / 64), Terrain.MOUNTAINS);
        }
        return builder;
    }

    private Board board(WorldMapBuilder builder) {
        var map = builder.build();
        var terrain = new TerrainResult.Ready(map, new Landmasses(map), new ObjectCounts(16, 8, 1, 1), List.of());
        return new Board(terrain, new SplittableRandom(1L));
    }
}
