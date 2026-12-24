package com.kniazkov.war.generation.validation;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Контрольные проливы, точные пороги и пригодность архипелага до расстановки. */
final class LandmassesTest {
    @Test
    void sameWaterBudgetSupportsOneTwoOrFourLandmasses() {
        var lake = new WorldMapBuilder(64);
        var strait = new WorldMapBuilder(64);
        var cross = new WorldMapBuilder(64);
        fill(lake, Terrain.WATER, 17, 16, 30, 32);
        fill(lake, Terrain.SWAMP, 16, 16, 1, 32);
        fill(lake, Terrain.SWAMP, 47, 16, 1, 32);
        fill(strait, Terrain.WATER, 24, 0, 15, 64);
        fill(strait, Terrain.SWAMP, 23, 0, 1, 32);
        fill(strait, Terrain.SWAMP, 39, 32, 1, 32);
        fill(cross, Terrain.WATER, 28, 0, 8, 64);
        fill(cross, Terrain.WATER, 0, 28, 64, 8);
        for (int x : List.of(27, 36)) {
            fill(cross, Terrain.SWAMP, x, 0, 1, 16);
            fill(cross, Terrain.SWAMP, x, 48, 1, 16);
        }
        assertEquals(List.of(3136), new Landmasses(lake.build()).areas());
        assertEquals(List.of(1536, 1600), new Landmasses(strait.build()).areas());
        assertEquals(List.of(784, 784, 784, 784), new Landmasses(cross.build()).areas());
    }

    @Test
    void bridgesDoNotJoinIslandsButDiagonalLandDoes() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(31, y), Terrain.RIVER);
        }
        Cell bridge = new Cell(31, 5);
        var land = new Landmasses(builder.bridge(bridge).build());
        assertTrue(land.island(bridge).isEmpty());
        assertEquals(List.of(1984, 2048), land.areas());
        assertThrows(IndexOutOfBoundsException.class, () -> land.island(new Cell(-1, 0)));
        var diagonal = sea().terrain(new Cell(0, 0), Terrain.SWAMP)
                .terrain(new Cell(1, 1), Terrain.MOUNTAINS).terrain(new Cell(63, 63), Terrain.PLAIN);
        var result = new Landmasses(diagonal.build());
        assertEquals(List.of(2, 1), result.areas());
        assertEquals(result.island(new Cell(0, 0)), result.island(new Cell(1, 1)));
    }

    @Test
    void exactlyTenPercentIsStillASmallIsland() {
        assertTrue(islands(90, 10).matches(Geography.MAINLAND, 0));
        assertFalse(islands(89, 11).matches(Geography.MAINLAND, 0));
        assertTrue(islands(50, 40, 10).matches(Geography.CONTINENTS, 2));
        assertFalse(islands(50, 40, 10).matches(Geography.CONTINENTS, 3));
        assertTrue(islands(50, 39, 11).matches(Geography.CONTINENTS, 3));
        assertFalse(islands(50, 39, 6, 5).matches(Geography.CONTINENTS, 2));
        assertFalse(islands(20, 20, 20, 20, 20).matches(Geography.CONTINENTS, 4));
    }

    @Test
    void archipelagoNeedsFiveDifferentCastleSitesAndAtMostFortyPercentOnOneIsland() {
        var valid = islands(40, 20, 15, 15, 10);
        assertTrue(valid.matches(Geography.ARCHIPELAGO, 0));
        assertTrue(valid.hasIslandSites());
        assertFalse(islands(41, 20, 15, 14, 10).matches(Geography.ARCHIPELAGO, 0));
        assertFalse(islands(30, 30, 20, 20).matches(Geography.ARCHIPELAGO, 0));
        assertFalse(islands(30, 30, 20, 19, 1).hasIslandSites());
    }

    @Test
    void disjointSeasCannotPoolTheirCandidateIslands() {
        var builder = sea();
        fill(builder, Terrain.PLAIN, 31, 0, 2, 64);
        for (int x : List.of(10, 50)) {
            fill(builder, Terrain.PLAIN, x, 12, 4, 4);
            fill(builder, Terrain.PLAIN, x, 35, 4, 4);
        }
        var separate = new Landmasses(builder.build());
        assertEquals(5, separate.areas().size());
        assertFalse(separate.hasIslandSites());
        fill(builder, Terrain.RIVER, 31, 0, 2, 1);
        assertTrue(new Landmasses(builder.build()).hasIslandSites());
    }

    private static Landmasses islands(int... sizes) {
        var builder = sea();
        int top = 0;
        for (int size : sizes) {
            for (int index = 0; index < size; index++) {
                builder.terrain(new Cell(10 + index % 5, top + index / 5), Terrain.PLAIN);
            }
            top += (size + 4) / 5 + 2;
        }
        return new Landmasses(builder.build());
    }

    private static WorldMapBuilder sea() {
        var builder = new WorldMapBuilder(64);
        fill(builder, Terrain.WATER, 0, 0, 64, 64);
        return builder;
    }

    private static void fill(WorldMapBuilder builder, Terrain type, int x, int y, int width, int height) {
        for (int row = y; row < y + height; row++) {
            for (int column = x; column < x + width; column++) {
                builder.terrain(new Cell(column, row), type);
            }
        }
    }
}
