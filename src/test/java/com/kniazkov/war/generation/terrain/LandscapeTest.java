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
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Сверка готового рельефа по клеткам независимо от рабочих массивов построителя. */
final class LandscapeTest {
    private static final List<Direction> CARDINAL = List.of(Direction.NORTH, Direction.EAST,
            Direction.SOUTH, Direction.WEST);

    @ParameterizedTest
    @EnumSource(Size.class)
    void generatesAllGeographiesAndPreservesTerrainTotals(Size size) {
        for (Geography type : List.of(Geography.MAINLAND, Geography.CONTINENTS, Geography.ARCHIPELAGO)) {
            var plan = plan(size, type, TerrainShares.DEFAULT, type.ordinal());
            assertEquals(512 / size.length(), plan.batchSize());
            var ready = generate(plan);
            assertTrue(ready.land().matches(type, plan.continents()));
            if (type == Geography.ARCHIPELAGO) {
                assertTrue(ready.land().hasIslandSites());
            }
            int[] counts = count(ready.map());
            checkTotals(plan, ready, counts);
            checkDrainage(ready.map(), counts[Terrain.RIVER.ordinal()]);
            checkPasses(ready);
        }
    }

    @Test
    void canFillTheWholeMapWithPlains() {
        var plan = plan(Size.SMALL, Geography.RANDOM, new TerrainShares(100, 0, 0, 0), 91);
        var ready = generate(plan);
        assertEquals(4096, count(ready.map())[Terrain.PLAIN.ordinal()]);
        assertEquals(List.of(4096), ready.land().areas());
        assertTrue(ready.passes().isEmpty());
    }

    @Test
    void riversHaveOutletsEvenWithoutMountains() {
        var plan = plan(Size.SMALL, Geography.CONTINENTS, new TerrainShares(90, 10, 0, 0), 66);
        var ready = generate(plan);
        int[] counts = count(ready.map());
        checkTotals(plan, ready, counts);
        assertTrue(counts[Terrain.RIVER.ordinal()] > 0);
        checkDrainage(ready.map(), counts[Terrain.RIVER.ordinal()]);
    }

    @Test
    void maximumMountainsAndForestProduceMarkedPassesWithoutWater() {
        var plan = plan(Size.SMALL, Geography.MAINLAND, new TerrainShares(50, 0, 25, 25), 712);
        var ready = generate(plan);
        checkTotals(plan, ready, count(ready.map()));
        assertFalse(ready.passes().isEmpty());
        checkPasses(ready);
        assertThrows(UnsupportedOperationException.class, () -> ready.passes().clear());
    }

    @Test
    void tightShorelineConvertsMissingSwampsToWater() {
        var field = new Field(64, new SplittableRandom(31));
        for (int index = 0; index < 4096; index++) {
            field.tiles[field.position(index)] = Terrain.PLAIN;
        }
        field.tiles[field.position(0)] = Terrain.WATER;
        assertTrue(new Vegetation(field).swamps(4));
        int[] counts = count(field.snapshot());
        assertEquals(3, counts[Terrain.SWAMP.ordinal()]);
        assertEquals(2, counts[Terrain.WATER.ordinal()]);
    }

    private static TerrainPlan plan(Size size, Geography type, TerrainShares shares, int seed) {
        var options = new MapOptions(size, type, shares, Density.LOW, Density.HIGH);
        return new TerrainPlan(new NewGame(options, Side.RED, List.of(Side.values())), seed);
    }

    private static TerrainResult.Ready generate(TerrainPlan plan) {
        for (int index = 1; index <= TerrainPlan.LIMIT; index++) {
            if (plan.attempt(index) instanceof TerrainResult.Ready ready) {
                return ready;
            }
        }
        return fail("Не построен рельеф " + plan.game().map());
    }

    private static int[] count(WorldMap map) {
        int[] counts = new int[Terrain.values().length];
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                Cell cell = new Cell(x, y);
                Terrain type = map.terrain(cell);
                counts[type.ordinal()]++;
                if (type == Terrain.HILLS || type == Terrain.SWAMP) {
                    assertTrue(Arrays.stream(Direction.values()).map(cell::step).filter(map::contains)
                            .map(map::terrain)
                            .anyMatch(t -> type == Terrain.HILLS ? t == Terrain.MOUNTAINS : t.water()));
                }
            }
        }
        return counts;
    }

    private static void checkTotals(TerrainPlan plan, TerrainResult.Ready ready, int[] counts) {
        int water = counts[Terrain.WATER.ordinal()] + counts[Terrain.RIVER.ordinal()];
        int solid = counts[Terrain.HILLS.ordinal()] + counts[Terrain.MOUNTAINS.ordinal()];
        assertEquals(plan.budget(), new TerrainBudget(counts[Terrain.PLAIN.ordinal()],
                water + counts[Terrain.SWAMP.ordinal()], solid, counts[Terrain.FOREST.ordinal()]));
        int land = plan.game().map().size().area() - water;
        assertEquals(land, ready.land().land());
        assertEquals(ObjectCounts.calculate(plan.game().map(), land), ready.objects());
    }

    private static void checkDrainage(WorldMap map, int expected) {
        int size = map.size();
        var queue = new ArrayDeque<Cell>();
        for (int index = 0; index < size * size; index++) {
            Cell cell = new Cell(index % size, index / size);
            if (map.terrain(cell) == Terrain.WATER) {
                queue.add(cell);
            }
        }
        boolean[] seen = new boolean[size * size];
        int rivers = 0;
        while (!queue.isEmpty()) {
            Cell current = queue.removeFirst();
            for (Direction direction : CARDINAL) {
                Cell next = current.step(direction);
                if (map.contains(next) && map.terrain(next) == Terrain.RIVER) {
                    int index = next.y() * size + next.x();
                    if (!seen[index]) {
                        seen[index] = true;
                        queue.add(next);
                        rivers++;
                    }
                }
            }
        }
        assertEquals(expected, rivers);
    }

    private static void checkPasses(TerrainResult.Ready ready) {
        for (ForestPass pass : ready.passes()) {
            assertEquals(Terrain.FOREST, ready.map().terrain(pass.center()));
            assertTrue(ready.map().hasGround(pass.first()));
            assertTrue(ready.map().hasGround(pass.second()));
            boolean vertical = pass.first().x() == pass.second().x();
            Cell left = pass.center().step(vertical ? Direction.WEST : Direction.NORTH);
            Cell right = pass.center().step(vertical ? Direction.EAST : Direction.SOUTH);
            assertEquals(Terrain.MOUNTAINS, ready.map().terrain(left));
            assertEquals(Terrain.MOUNTAINS, ready.map().terrain(right));
        }
    }
}
