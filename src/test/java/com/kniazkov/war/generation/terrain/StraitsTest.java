package com.kniazkov.war.generation.terrain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки ширины морских проливов на тех же картах, что в документации. */
final class StraitsTest {
    @Test
    void continentalChannelsKeepNarrowsAndOpenIntoSeas() {
        checkExample(Geography.CONTINENTS, 2);
    }

    @Test
    void archipelagoKeepsNarrowsAndHasRoomToSailBetweenIslands() {
        checkExample(Geography.ARCHIPELAGO, 3);
    }

    @ParameterizedTest
    @EnumSource(Size.class)
    void wideningNeitherSpendsRiverWaterNorSplitsOrMergesLand(Size size) {
        int sea = size.area() * 7 / 32;
        for (int count : List.of(2, 4, 6, 10)) {
            var field = new Field(size.length(), new SplittableRandom(73L));
            assertTrue(new Coasts(field).grow(count, size.area() - sea));
            var land = new Landmasses(field.snapshot());
            assertEquals(count, land.areas().size());
            assertEquals(size.area() - sea, land.land());
        }
    }

    @Test
    void aBayOnOneIslandNeedsNoRedistribution() {
        var field = new Field(64, new SplittableRandom(5L));
        int[] owners = new int[field.tiles.length];
        for (int index = 0; index < 4096; index++) {
            if (index % 64 != 32 || index < 64) {
                int position = field.position(index);
                field.tiles[position] = Terrain.PLAIN;
                owners[position] = 1;
            }
        }
        assertEquals(0, new Straits(field, owners).budget(63));
    }

    private void checkExample(Geography type, long seed) {
        var map = new MapOptions(Size.MEDIUM, type, TerrainShares.DEFAULT, Density.MEDIUM, Density.MEDIUM);
        var plan = new TerrainPlan(new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE)), seed);
        var ready = assertInstanceOf(TerrainResult.Ready.class, plan.attempt(1));
        var basins = new ArrayList<Cell>();
        boolean narrow = false;
        boolean wide = false;
        int water = 0;
        for (int index = 0; index < map.size().area(); index++) {
            var cell = new Cell(index % 128, index / 128);
            if (ready.map().terrain(cell) == Terrain.WATER) {
                water++;
            } else if (ready.land().island(cell).isPresent()) {
                for (Direction direction : List.of(Direction.EAST, Direction.SOUTH)) {
                    int width = width(ready, cell, direction, basins);
                    narrow |= width >= 1 && width <= 3;
                    wide |= width >= 8 && width <= 16;
                }
            }
        }
        assertEquals(3584, water);
        assertTrue(narrow);
        assertTrue(wide);
        assertTrue(basins.stream().anyMatch(a -> basins.stream().anyMatch(b -> apart(a, b))));
    }

    // Отрезок воды между разными массивами. Не учитываем реки, заливы и океан на границе.
    private int width(TerrainResult.Ready ready, Cell from, Direction direction, List<Cell> basins) {
        Cell to = from.step(direction);
        int width = 0;
        WorldMap map = ready.map();
        while (map.contains(to) && map.terrain(to) == Terrain.WATER) {
            width++;
            to = to.step(direction);
        }
        if (!map.contains(to) || ready.land().island(to).isEmpty()
                || ready.land().island(from).equals(ready.land().island(to))) {
            return 0;
        }
        if (width >= 8) {
            Cell middle = new Cell((from.x() + to.x() + 1) / 2, (from.y() + to.y() + 1) / 2);
            if (openSea(map, middle)) {
                basins.add(middle);
            }
        }
        return width;
    }

    // Косое пересечение узкой полосы само по себе не доказывает, что пролив широк.
    private boolean openSea(WorldMap map, Cell middle) {
        if (middle.x() < 12 || middle.x() > 116 || middle.y() < 12 || middle.y() > 116) {
            return false;
        }
        for (int y = middle.y() - 4; y < middle.y() + 4; y++) {
            for (int x = middle.x() - 4; x < middle.x() + 4; x++) {
                if (map.terrain(new Cell(x, y)) != Terrain.WATER) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean apart(Cell first, Cell second) {
        return Math.max(Math.abs(first.x() - second.x()), Math.abs(first.y() - second.y())) >= 32;
    }
}
