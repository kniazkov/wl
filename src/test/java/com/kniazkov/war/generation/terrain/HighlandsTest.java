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
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Толщина хребтов, группировка гор и целостность склонов в местах перевалов. */
final class HighlandsTest {
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST,
            Direction.SOUTH, Direction.WEST);

    @ParameterizedTest
    @EnumSource(value = Geography.class, names = {"MAINLAND", "CONTINENTS", "ARCHIPELAGO"})
    void examplesHaveBroadRangesAndFoothills(Geography geography) {
        var options = new MapOptions(Size.MEDIUM, geography, TerrainShares.DEFAULT, Density.MEDIUM, Density.MEDIUM);
        var game = new NewGame(options, Side.RED, List.of(Side.RED, Side.BLUE));
        var plan = new TerrainPlan(game, geography.ordinal());
        var ready = assertInstanceOf(TerrainResult.Ready.class, plan.attempt(1));
        WorldMap map = ready.map();
        var mountains = cells(map, Terrain.MOUNTAINS);
        var hills = cells(map, Terrain.HILLS);
        assertEquals(plan.budget().highlands(), hills.size() + mountains.size());
        assertTrue(hills.size() * 10 >= plan.budget().highlands() * 3);
        assertThick(mountains);
        for (Cell plain : cells(map, Terrain.PLAIN)) {
            assertFalse(mountains.contains(plain.step(Direction.NORTH))
                    && mountains.contains(plain.step(Direction.SOUTH)), plain::toString);
            assertFalse(mountains.contains(plain.step(Direction.EAST))
                    && mountains.contains(plain.step(Direction.WEST)), plain::toString);
        }
        for (Cell hill : hills) {
            assertTrue(Arrays.stream(Direction.values()).map(hill::step).anyMatch(mountains::contains));
        }
        int groups = countRanges(mountains);
        assertTrue(groups > 1 && groups <= 30);
        assertFalse(ready.passes().isEmpty());
    }

    @Test
    void southwestPassIncludesBothFoothillEntrances() {
        var options = new MapOptions(Size.MEDIUM, Geography.MAINLAND, new TerrainShares(35, 25, 25, 15),
                Density.MEDIUM, Density.MEDIUM);
        var game = new NewGame(options, Side.RED, List.of(Side.RED, Side.BLUE));
        var map = assertInstanceOf(TerrainResult.Ready.class, new TerrainPlan(game, 1L).attempt(1)).map();
        for (int x = 26; x <= 31; x++) {
            assertEquals(Terrain.HILLS, map.terrain(new Cell(x, 116)));
        }
        assertEquals(Terrain.PLAIN, map.terrain(new Cell(32, 116)));
    }

    @Test
    void onlyPlainsInTheNarrowPassReceiveHills() {
        var field = rectangle(8, 4);
        for (int y = 10; y < 14; y++) {
            field.tiles[field.position(new Cell(11, y))] = Terrain.PLAIN;
            field.tiles[field.position(new Cell(14, y))] = Terrain.PLAIN;
            field.tiles[field.position(new Cell(15, y))] = Terrain.PLAIN;
        }
        field.tiles[field.position(new Cell(11, 11))] = Terrain.FOREST;
        field.tiles[field.position(new Cell(11, 12))] = Terrain.RIVER;
        field.tiles[field.position(new Cell(9, 9))] = Terrain.HILLS;
        field.tiles[field.position(new Cell(18, 14))] = Terrain.HILLS;
        field.tiles[field.position(new Cell(18, 11))] = Terrain.HILLS;

        assertTrue(new Highlands(field).finishPasses());
        var map = field.snapshot();
        assertEquals(Set.of(new Cell(11, 10), new Cell(11, 13), new Cell(18, 11)), cells(map, Terrain.HILLS));
        assertEquals(Terrain.FOREST, map.terrain(new Cell(11, 11)));
        assertEquals(Terrain.RIVER, map.terrain(new Cell(11, 12)));
        for (int y = 10; y < 14; y++) {
            assertEquals(Terrain.PLAIN, map.terrain(new Cell(14, y)));
            assertEquals(Terrain.PLAIN, map.terrain(new Cell(15, y)));
        }
    }

    @Test
    void passOpensBothEndsAndLeavesTwoThickSlopes() {
        var field = rectangle(18, 4);
        boolean[] pass = new boolean[field.tiles.length];
        assertEquals(4, new MountainPasses(field).open(pass, 72));
        var map = field.snapshot();
        var mountains = cells(map, Terrain.MOUNTAINS);
        assertEquals(68, mountains.size());
        assertThick(mountains);
        assertEquals(2, countRanges(mountains));
        int column = -1;
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 18; x++) {
                var cell = new Cell(x + 10, y + 10);
                if (map.terrain(cell) == Terrain.PLAIN) {
                    assertTrue(pass[field.position(cell)]);
                    assertTrue(column == -1 || column == x);
                    column = x;
                }
            }
        }
        assertTrue(column >= 2 && column <= 15);
    }

    @Test
    void narrowRidgeIsNeverCutIntoThinWalls() {
        var field = rectangle(2, 32);
        assertEquals(0, new MountainPasses(field).open(new boolean[field.tiles.length], 64));
        assertEquals(64, cells(field.snapshot(), Terrain.MOUNTAINS).size());
    }

    @Test
    void lackOfFoothillsDoesNotScatterSinglePeaks() {
        var field = rectangle(4, 4);
        assertFalse(new Highlands(field).foothills(21));
        assertEquals(16, cells(field.snapshot(), Terrain.MOUNTAINS).size());
    }

    private Field rectangle(int width, int height) {
        var field = new Field(64, new SplittableRandom(13));
        for (int i = 0; i < field.size * field.size; i++) {
            field.tiles[field.position(i)] = Terrain.PLAIN;
        }
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                field.tiles[field.position(new Cell(x + 10, y + 10))] = Terrain.MOUNTAINS;
            }
        }
        return field;
    }

    private Set<Cell> cells(WorldMap map, Terrain terrain) {
        Set<Cell> result = new HashSet<>();
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                var cell = new Cell(x, y);
                if (map.terrain(cell) == terrain) {
                    result.add(cell);
                }
            }
        }
        return result;
    }

    private void assertThick(Set<Cell> mountains) {
        Set<Cell> covered = new HashSet<>();
        for (Cell cell : mountains) {
            var square = List.of(cell, cell.step(Direction.EAST), cell.step(Direction.SOUTH),
                    cell.step(Direction.SOUTH_EAST));
            if (mountains.containsAll(square)) {
                covered.addAll(square);
            }
        }
        assertEquals(mountains, covered);
    }

    private int countRanges(Set<Cell> mountains) {
        var left = new HashSet<>(mountains);
        var queue = new ArrayDeque<Cell>();
        int count = 0;
        while (!left.isEmpty()) {
            Cell start = left.iterator().next();
            left.remove(start);
            queue.add(start);
            count++;
            while (!queue.isEmpty()) {
                var current = queue.remove();
                for (var side : SIDES) {
                    Cell next = current.step(side);
                    if (left.remove(next)) {
                        queue.add(next);
                    }
                }
            }
        }
        return count;
    }
}
