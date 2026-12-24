package com.kniazkov.war.generation.placement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import com.kniazkov.war.generation.terrain.TerrainResult;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Примеры документации, сохранение исходных слоёв и независимость параллельных попыток. */
final class PlacementPlanTest {
    @Test
    void oneNeutralHarborOnEachSmallIsland() {
        var layout = example(Geography.CONTINENTS, 2L);
        assertEquals(List.of(14, 1, 14, 1, 19), layout.castlesByIsland());
        var land = layout.terrain().land();
        for (int number : List.of(2, 4)) {
            var island = layout.map().objects(Type.CASTLE).stream()
                    .filter(c -> land.island(c.origin()).orElseThrow() == number).findFirst().orElseThrow();
            assertFalse(layout.starts().contains(island.origin()));
            assertFalse(layout.map().shipExits(island.origin()).isEmpty());
        }
        assertEquals(Set.of(1, 3), layout.starts().stream().map(c -> land.island(c).orElseThrow())
                .collect(Collectors.toSet()));
    }

    @Test
    void archipelagoHasCastlesOnAtLeastFiveIslandsOnOneSea() {
        var layout = example(Geography.ARCHIPELAGO, 3L);
        var land = layout.terrain().land();
        var bySea = new HashMap<Integer, Set<Integer>>();
        for (var castle : layout.map().objects(Type.CASTLE)) {
            var exits = layout.map().shipExits(castle.origin());
            var waters = exits.stream().map(cell -> land.waterBody(cell).orElseThrow()).distinct().toList();
            assertTrue(waters.size() <= 1);
            if (!waters.isEmpty()) {
                bySea.computeIfAbsent(waters.getFirst(), id -> new HashSet<>())
                        .add(land.island(castle.origin()).orElseThrow());
            }
        }
        assertTrue(bySea.values().stream().anyMatch(islands -> islands.size() >= 5));
        assertEquals(6, layout.castlesByIsland().stream().filter(n -> n > 0).count());
    }

    @Test
    void uninhabitedSeaAndProtectedPassesStayIntact() {
        var layout = example(Geography.MAINLAND, 1L);
        var terrain = layout.terrain();
        assertFalse(terrain.passes().isEmpty());
        for (var pass : terrain.passes()) {
            for (var cell : List.of(pass.center(), pass.first(), pass.second())) {
                assertTrue(layout.map().objectAt(cell).isEmpty());
            }
        }
        assertEquals(List.of(49), layout.castlesByIsland());
        assertThrows(UnsupportedOperationException.class, () -> layout.starts().clear());
        assertThrows(UnsupportedOperationException.class, () -> layout.castlesByIsland().clear());
    }

    @Test
    void eightStartsOnSmallPlainLeaveMoreThanTwoCavalryRoundsBeforeRoads() {
        var map = new MapOptions(Size.SMALL, Geography.MAINLAND, new TerrainShares(100, 0, 0, 0),
                Density.MEDIUM, Density.MEDIUM);
        var plan = new PlacementPlan(new NewGame(map, Side.RED, List.of(Side.values())), 11L);
        var result = assertInstanceOf(PlacementResult.Ready.class, plan.attempt(1));
        assertEquals(8, new HashSet<>(result.starts()).size());
        assertEquals(16, result.map().objects(Type.CASTLE).size());
        assertEquals(8, result.map().objects(Type.RUINS).size());
        for (var first : result.starts()) {
            for (var second : result.starts()) {
                if (!first.equals(second)) {
                    assertTrue((distance(first, second) - 2) * 2 > 40);
                }
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Size.class)
    void denseMapsPreserveSitesAndSeparateRuinsFromAllStarts(Size size) {
        var map = new MapOptions(size, Geography.MAINLAND, new TerrainShares(50, 0, 25, 25),
                Density.HIGH, Density.HIGH);
        var plan = new PlacementPlan(new NewGame(map, Side.RED, List.of(Side.values())), 54L);
        var result = assertInstanceOf(PlacementResult.Ready.class, plan.attempt(1));
        checkObjects(result);
        assertEquals(8, result.starts().size());
        for (Cell start : result.starts()) {
            assertEquals(Type.CASTLE, result.map().objectById(start).orElseThrow().type());
            for (var ruin : result.map().objects(Type.RUINS)) {
                for (int x = 0; x < 2; x++) {
                    for (int y = 0; y < 2; y++) {
                        assertTrue(distance(new Cell(start.x() + x, start.y() + y), ruin.origin()) > 6);
                    }
                }
            }
        }
    }

    @Test
    void denseRuinsDoNotCollapseIntoTheFirstRowsAfterDistancePenalties() {
        var map = new MapOptions(Size.LARGE, Geography.MAINLAND, new TerrainShares(100, 0, 0, 0),
                Density.HIGH, Density.HIGH);
        var plan = new PlacementPlan(new NewGame(map, Side.RED, List.of(Side.values())), 7L);
        var result = assertInstanceOf(PlacementResult.Ready.class, plan.attempt(1));
        var ruins = result.map().objects(Type.RUINS);
        assertEquals(192, ruins.size());
        int[] rows = new int[8];
        int[] columns = new int[8];
        for (var ruin : ruins) {
            rows[ruin.origin().y() / 32]++;
            columns[ruin.origin().x() / 32]++;
        }
        for (int i = 0; i < 8; i++) {
            assertTrue(rows[i] >= 12 && rows[i] <= 36);
            assertTrue(columns[i] >= 12 && columns[i] <= 36);
        }
    }

    @Test
    void sameNumbersSurviveColorChangesAndConcurrentCalls() throws Exception {
        var map = new MapOptions(Size.SMALL, Geography.RANDOM, TerrainShares.DEFAULT, Density.LOW, Density.HIGH);
        var game = new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE));
        var other = new NewGame(map, Side.GREEN, List.of(Side.BLACK, Side.GREEN));
        var plan = new PlacementPlan(game, 351L);
        var reference = new PlacementPlan(other, 351L);
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(0));
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(129));
        try (var pool = Executors.newFixedThreadPool(3)) {
            var numbers = List.of(128, 2, 1, 1, 7, 2);
            var results = numbers.stream().map(n -> pool.submit(() -> describe(plan.attempt(n)))).toList();
            for (int i = 0; i < numbers.size(); i++) {
                assertEquals(describe(reference.attempt(numbers.get(i))), results.get(i).get());
            }
        }
    }

    @Test
    void respectsTerrainFailuresWithoutRetrying() {
        var map = new MapOptions(Size.SMALL, Geography.CONTINENTS, new TerrainShares(70, 15, 0, 15),
                Density.HIGH, Density.HIGH);
        var game = new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE));
        var plan = new PlacementPlan(game, 1151L);
        var reason = assertInstanceOf(TerrainResult.Failure.class, plan.terrain().attempt(1));
        assertEquals(new PlacementResult.Rejected(reason), plan.attempt(1));
        assertInstanceOf(PlacementResult.Ready.class, plan.attempt(2));
    }

    private Object describe(PlacementResult result) {
        if (result instanceof PlacementResult.Ready ready) {
            return List.of(ready.starts(), ready.castlesByIsland(), ready.shortages(),
                    Arrays.stream(Type.values()).map(ready.map()::objects).toList());
        }
        return result;
    }

    private PlacementResult.Ready example(Geography type, long seed) {
        var options = new MapOptions(Size.MEDIUM, type, TerrainShares.DEFAULT, Density.MEDIUM, Density.MEDIUM);
        var game = new NewGame(options, Side.RED, List.of(Side.RED, Side.BLUE));
        var result = assertInstanceOf(PlacementResult.Ready.class, new PlacementPlan(game, seed).attempt(1));
        WorldMap original = assertInstanceOf(TerrainResult.Ready.class, new TerrainPlan(game, seed).attempt(1)).map();
        for (int i = 0; i < options.size().area(); i++) {
            var cell = new Cell(i % original.size(), i / original.size());
            assertEquals(original.terrain(cell), result.map().terrain(cell));
            assertTrue(result.terrain().map().objectAt(cell).isEmpty());
        }
        checkObjects(result);
        for (Type building : List.of(Type.TEMPLE, Type.LIBRARY)) {
            var pair = result.map().objects(building);
            assertTrue(distance(pair.getFirst().origin(), pair.getLast().origin()) >= 16);
        }
        return result;
    }

    private void checkObjects(PlacementResult.Ready result) {
        var map = result.map();
        var counts = result.terrain().objects();
        assertEquals(counts.castles(), map.objects(Type.CASTLE).size());
        assertEquals(counts.ruins(), map.objects(Type.RUINS).size());
        assertEquals(counts.temples(), map.objects(Type.TEMPLE).size());
        assertEquals(counts.libraries(), map.objects(Type.LIBRARY).size());
        assertTrue(result.shortages().isEmpty());
        for (Type type : Type.values()) {
            for (MapObject object : map.objects(type)) {
                for (int x = 0; x < type.size(); x++) {
                    for (int y = 0; y < type.size(); y++) {
                        var cell = new Cell(object.origin().x() + x, object.origin().y() + y);
                        assertTrue(result.terrain().map().hasGround(cell));
                        assertSame(object, map.objectAt(cell).orElseThrow());
                    }
                }
            }
        }
    }

    private int distance(Cell a, Cell b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
    }
}
