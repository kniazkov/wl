package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.generation.placement.PlacementResult;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import com.kniazkov.war.generation.terrain.TerrainResult;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет сеть на реальных картах всех размеров и воспроизводимость серии. */
final class RoadPlanTest {
    @ParameterizedTest
    @EnumSource(value = Geography.class, names = {"MAINLAND", "CONTINENTS", "ARCHIPELAGO"})
    void mapsInDocumentationPreserveTheirObjectsAndTerrain(Geography geography) {
        int seed = switch (geography) {
            case MAINLAND -> 1;
            case CONTINENTS -> 2;
            case ARCHIPELAGO -> 3;
            case RANDOM -> throw new AssertionError();
        };
        var plan = plan(Size.MEDIUM, geography, seed);
        var result = assertInstanceOf(RoadResult.Ready.class, plan.attempt(1));
        var source = assertInstanceOf(PlacementResult.Ready.class, plan.placement().attempt(1));
        assertEquals(source.starts(), result.placement().starts());
        assertEquals(12, result.plannedIsolated());
        assertEquals(result.plannedIsolated(), result.isolated().size());
        assertEquals(result.plannedTrunks(), result.trunks());
        assertFalse(result.bridges().isEmpty());
        checkGroups(result);
        checkLayers(result, source.map());
        checkApproaches(result);
        assertThrows(UnsupportedOperationException.class, () -> result.groups().getFirst().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.bridges().getFirst().span().clear());
    }

    @ParameterizedTest
    @EnumSource(Size.class)
    void sizesAllowRealRoadsAndRetainDisconnectedCastles(Size size) {
        var roads = plan(size, Geography.MAINLAND, 1);
        var terrain = roads.placement().terrain();
        int first = IntStream.rangeClosed(1, TerrainPlan.LIMIT)
                .filter(n -> terrain.attempt(n) instanceof TerrainResult.Ready).findFirst().orElseThrow();
        var result = assertInstanceOf(RoadResult.Ready.class, roads.attempt(first));
        assertFalse(result.isolated().isEmpty());
        assertFalse(result.groups().isEmpty());
        checkGroups(result);
        checkLayers(result, result.placement().map());
    }

    @Test
    void parallelOrderDoesNotChangeRoadsOrRejections() throws Exception {
        var plan = plan(Size.SMALL, Geography.RANDOM, 54L);
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(0));
        assertThrows(IllegalArgumentException.class, () -> plan.attempt(129));
        try (var pool = Executors.newFixedThreadPool(3)) {
            var numbers = List.of(1, 2, 128, 7, 2);
            var tasks = numbers.stream().map(n -> pool.submit(() -> describe(plan.attempt(n)))).toList();
            for (int i = numbers.size() - 1; i >= 0; i--) {
                assertEquals(describe(plan.attempt(numbers.get(i))), tasks.get(i).get());
            }
        }
    }

    @Test
    void rejectedTerrainUsesTheSameAttemptNumber() {
        var map = new MapOptions(Size.SMALL, Geography.CONTINENTS, new TerrainShares(70, 15, 0, 15),
                Density.HIGH, Density.HIGH);
        var game = new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE));
        var plan = new RoadPlan(game, 1151L);
        assertEquals(new RoadResult.Rejected(plan.placement().attempt(1)), plan.attempt(1));
        assertInstanceOf(RoadResult.Ready.class, plan.attempt(2));
    }

    private void checkGroups(RoadResult.Ready result) {
        var map = result.map();
        Set<Cell> used = new HashSet<>();
        for (var group : result.groups()) {
            assertTrue(group.size() >= 2 && group.size() <= 4);
            for (var castle : group) {
                assertTrue(used.add(castle));
                assertEquals(Type.CASTLE, map.objectById(castle).orElseThrow().type());
                assertFalse(result.isolated().contains(castle));
            }
        }
        for (var castle : map.objects(Type.CASTLE)) {
            boolean road = false;
            for (var tile : map.ring(castle, 1)) {
                road |= map.hasRoad(tile);
            }
            assertEquals(!road, result.isolated().contains(castle.origin()));
        }
    }

    private void checkLayers(RoadResult.Ready result, WorldMap before) {
        var map = result.map();
        for (var type : Type.values()) {
            assertEquals(before.objects(type), map.objects(type));
        }
        for (var castle : map.objects(Type.CASTLE)) {
            assertEquals(before.shipExits(castle.origin()), map.shipExits(castle.origin()));
        }
        var spans = new HashSet<Cell>();
        for (var bridge : result.bridges()) {
            assertTrue(bridge.span().size() == 1 || bridge.span().size() == 2);
            assertTrue(map.hasRoad(bridge.first()) && map.hasRoad(bridge.last()));
            for (var cell : bridge.span()) {
                assertTrue(spans.add(cell));
                assertEquals(Terrain.RIVER, map.terrain(cell));
                assertEquals(1, MovementProfile.SHIP.entryCost(map, cell).orElseThrow());
            }
        }
        for (int i = 0; i < map.size() * map.size(); i++) {
            var cell = new Cell(i % map.size(), i / map.size());
            assertEquals(before.terrain(cell), map.terrain(cell));
            assertFalse(before.hasRoad(cell));
            assertEquals(spans.contains(cell), map.hasBridge(cell));
            if (map.hasRoad(cell)) {
                assertTrue(map.objectAt(cell).isEmpty());
                assertTrue(before.hasGround(cell) || spans.contains(cell));
                assertEquals(1, MovementProfile.LAND.entryCost(map, cell).orElseThrow());
            }
        }
    }

    private void checkApproaches(RoadResult.Ready result) {
        var grid = new RoadGrid(result.map());
        var travel = new Travel(grid);
        for (var cell : result.placement().starts()) {
            assertFalse(travel.earlyRuins(grid.square(cell)));
        }
        for (var pass : result.placement().terrain().passes()) {
            int first = grid.index(pass.first());
            int second = grid.index(pass.second());
            assertTrue(travel.cost(first, second, grid.archer, -1) < travel.cost(first, second, grid.ground, -1));
        }
    }

    private Object describe(RoadResult result) {
        if (result instanceof RoadResult.Ready ready) {
            StringBuilder tiles = new StringBuilder();
            var map = ready.map();
            for (int i = 0; i < map.size() * map.size(); i++) {
                tiles.append(map.hasRoad(new Cell(i % map.size(), i / map.size())) ? '1' : '0');
            }
            return List.of(ready.groups(), ready.isolated(), ready.trunks(), ready.bridges(), tiles.toString());
        }
        return result;
    }

    private RoadPlan plan(Size size, Geography geography, long seed) {
        var map = new MapOptions(size, geography, TerrainShares.DEFAULT, Density.MEDIUM, Density.MEDIUM);
        var game = new NewGame(map, Side.RED, List.of(Side.RED, Side.BLUE));
        return new RoadPlan(game, seed);
    }
}
