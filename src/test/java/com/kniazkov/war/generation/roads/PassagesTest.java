package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.placement.PlacementResult;
import com.kniazkov.war.generation.terrain.ForestPass;
import com.kniazkov.war.generation.terrain.ObjectCounts;
import com.kniazkov.war.generation.terrain.TerrainResult;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Контрольные ситуации из ТЗ для обходов, обороны переправ и раннего подхода. */
final class PassagesTest {
    @Test
    void diagonalDetourAroundOccupiedBridgeCostsFifteen() {
        checkBridge(6, 15);
    }

    @Test
    void oneStackCanCloseBridgeInLineWithRidge() {
        checkBridge(7, Integer.MAX_VALUE);
    }

    private void checkBridge(int ridge, int blockedCost) {
        var builder = rectangle(13, 9);
        for (int y = 1; y <= 4; y++) {
            builder.terrain(new Cell(ridge, y), Terrain.MOUNTAINS);
        }
        for (int y = 5; y <= 9; y++) {
            builder.terrain(new Cell(7, y), Terrain.RIVER);
        }
        for (int x = 2; x <= 12; x++) {
            builder.road(new Cell(x, 7));
        }
        builder.bridge(new Cell(7, 7));
        var grid = new RoadGrid(builder.build());
        var travel = new Travel(grid);
        int a = grid.index(new Cell(2, 7));
        int b = grid.index(new Cell(12, 7));
        int bridge = grid.index(new Cell(7, 7));
        assertEquals(10, travel.cost(a, b, grid.ground, -1));
        assertEquals(blockedCost, travel.cost(a, b, grid.ground, bridge));
        assertEquals(blockedCost < Integer.MAX_VALUE, travel.bypass(a, b, bridge));
    }

    @Test
    void distantTrunkCanEraseAdvantageWithoutEnteringForest() {
        var builder = rectangle(11, 9);
        var pass = new ForestPass(new Cell(6, 7), new Cell(2, 7), new Cell(10, 7));
        for (int y = 1; y <= 9; y++) {
            if (y != 2) {
                builder.terrain(new Cell(6, y), Terrain.MOUNTAINS);
            }
        }
        builder.terrain(pass.center(), Terrain.FOREST);
        for (int x = 2; x <= 10; x++) {
            if (x != 6) {
                builder.road(new Cell(x, 7));
            }
        }
        var grid = new RoadGrid(builder.build());
        var safety = new Safeguards(grid, layout(grid.map, List.of(pass), List.of()));
        var travel = new Travel(grid);
        int a = grid.index(pass.first());
        int b = grid.index(pass.second());
        assertEquals(13, travel.cost(a, b, grid.ground, -1));
        assertEquals(10, travel.cost(a, b, grid.archer, -1));
        assertEquals(0, grid.building[grid.index(pass.center())]);
        var change = new ArrayList<Integer>();
        for (int delta = 1; delta <= 5; delta++) {
            change.add(grid.index(new Cell(1 + delta, 7 - delta)));
            change.add(grid.index(new Cell(11 - delta, 7 - delta)));
        }
        change.forEach(tile -> grid.roads[tile] = true);
        assertEquals(10, travel.cost(a, b, grid.ground, -1));
        assertEquals(10, travel.cost(a, b, grid.archer, -1));
        assertFalse(safety.safe(change, false));
    }

    @Test
    void newBridgeMustNotBypassProtectedMountainPass() {
        var builder = rectangle(13, 9);
        for (int y = 1; y <= 9; y++) {
            builder.terrain(new Cell(6, y), Terrain.MOUNTAINS);
        }
        var pass = new ForestPass(new Cell(6, 2), new Cell(5, 2), new Cell(7, 2));
        var river = new Cell(6, 8);
        builder.terrain(pass.center(), Terrain.FOREST);
        builder.terrain(river, Terrain.RIVER);
        var grid = new RoadGrid(builder.build());
        var checks = new Safeguards(grid, layout(grid.map, List.of(pass), List.of()));
        grid.roads[grid.index(river)] = true;
        assertFalse(checks.safe(List.of(grid.index(river)), true));
    }

    @Test
    void aProtectedCutSeparatesOnlyCastlesOnOppositeSides() {
        var builder = rectangle(29, 15);
        for (int y = 1; y <= 15; y++) {
            builder.terrain(new Cell(14, y), Terrain.MOUNTAINS);
        }
        var pass = new ForestPass(new Cell(14, 7), new Cell(13, 7), new Cell(15, 7));
        builder.terrain(pass.center(), Terrain.FOREST);
        builder.place(new MapObject(Type.CASTLE, new Cell(3, 4)));
        builder.place(new MapObject(Type.CASTLE, new Cell(9, 4)));
        builder.place(new MapObject(Type.CASTLE, new Cell(22, 4)));
        var grid = new RoadGrid(builder.build());
        var checks = new Safeguards(grid, layout(grid.map, List.of(pass), List.of()));
        assertTrue(checks.separated(0, 2));
        assertTrue(checks.separated(2, 1));
        assertFalse(checks.separated(0, 1));
    }

    @Test
    void tenRoadStepsPermitExplorationButElevenDoNot() {
        for (int steps : List.of(10, 11)) {
            var start = new Cell(10, 10);
            var builder = new WorldMapBuilder(64);
            builder.place(new MapObject(Type.CASTLE, start));
            builder.place(new MapObject(Type.RUINS, new Cell(12 + steps, 10)));
            var grid = new RoadGrid(builder.build());
            var safety = new Safeguards(grid, layout(grid.map, List.of(), List.of(start)));
            var change = new ArrayList<Integer>();
            for (int step = 1; step <= steps; step++) {
                int tile = grid.index(new Cell(11 + step, 10));
                grid.roads[tile] = true;
                change.add(tile);
            }
            assertEquals(steps == 11, safety.safe(change, false));
        }
    }

    @Test
    void rejectedShortcutLeavesPreviousRoadUntouched() {
        var builder = rectangle(34, 2);
        var first = new Cell(1, 1);
        var second = new Cell(28, 1);
        builder.place(new MapObject(Type.CASTLE, first));
        builder.place(new MapObject(Type.CASTLE, second));
        builder.road(new Cell(13, 1));
        var grid = new RoadGrid(builder.build());
        var start = layout(grid.map, List.of(), List.of(first, second));
        var search = new RoadSearch(grid, new SplittableRandom(43L));
        var paving = new Paving(grid, search, new Safeguards(grid, start));
        assertFalse(paving.connect(new Neighbors.Link(0, 1, 50, 25, 0, 0), false));
        for (int i = 0; i < grid.roads.length; i++) {
            assertEquals(i == grid.index(new Cell(13, 1)), grid.roads[i]);
        }
    }

    private WorldMapBuilder rectangle(int width, int height) {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                if (x == 0 || y == 0 || x > width || y > height) {
                    builder.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                }
            }
        }
        return builder;
    }

    private PlacementResult.Ready layout(WorldMap map, List<ForestPass> passes, List<Cell> starts) {
        var counts = new ObjectCounts(map.objects(Type.CASTLE).size(), map.objects(Type.RUINS).size(), 0, 0);
        var terrain = new TerrainResult.Ready(map, new Landmasses(map), counts, passes);
        return new PlacementResult.Ready(terrain, map, starts, List.of(counts.castles()), List.of());
    }
}
