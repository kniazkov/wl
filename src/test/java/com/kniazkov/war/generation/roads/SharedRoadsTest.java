package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.roads.Neighbors.Link;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Совместное использование дороги у края карты и на перевале. */
final class SharedRoadsTest {
    @Test
    void existingRoadWithBothEntrancesNeedsNoParallelRow() {
        var grid = new RoadGrid(parallel(2, 10).build());
        assertTrue(lay(grid).isEmpty());
        for (int x = 2; x <= 10; x++) {
            assertTrue(grid.roads[grid.index(new Cell(x, 1))]);
        }
    }

    @Test
    void bothEntrancesRemainWhenOnlyTheMiddleCanBeShared() {
        var grid = new RoadGrid(parallel(3, 9).build());
        assertEquals(List.of(new Cell(2, 0), new Cell(10, 0)), lay(grid));
    }

    @Test
    void aDistantBypassDoesNotJustifyCuttingTheDirectConnection() {
        var builder = parallel(2, 5);
        for (int x = 7; x <= 10; x++) {
            builder.road(new Cell(x, 1));
        }
        for (int y = 2; y <= 5; y++) {
            builder.road(new Cell(5, y)).road(new Cell(7, y));
        }
        builder.road(new Cell(6, 5));
        assertEquals(List.of(new Cell(6, 0)), lay(new RoadGrid(builder.build())));
    }

    @Test
    void riverSpanAndBothBanksStayEvenBesideAnOlderRoad() {
        var builder = parallel(2, 10).terrain(new Cell(6, 0), Terrain.RIVER);
        var grid = new RoadGrid(builder.build());
        assertEquals(List.of(new Cell(5, 0), new Cell(6, 0), new Cell(7, 0)), lay(grid));
        assertTrue(grid.snapshot().hasBridge(new Cell(6, 0)));
    }

    // Два исходных маршрута на юго-востоке материка до изменения цены прохода через горы.
    @Test
    void southeastPassCarriesOneDiagonalWithBranchesToBothSouthernCastles() {
        var grid = southeastPass();
        new SharedRoads(grid).lay(easternRoute().stream().map(grid::index).toList(), new Link(0, 2, 48, 24, 0, 0));
        var map = grid.snapshot();
        for (int step = 0; step < 4; step++) {
            assertTrue(map.hasRoad(new Cell(106 + step, 118 - step)));
            assertFalse(map.hasRoad(new Cell(107 + step, 118 - step)));
        }
        assertTrue(map.hasRoad(new Cell(105, 119)));
        assertTrue(map.hasRoad(new Cell(107, 119)));
        assertTrue(map.hasRoad(new Cell(111, 110)));
        assertFalse(map.hasRoad(new Cell(109, 110)));
    }

    private RoadGrid southeastPass() {
        var builder = new WorldMapBuilder(128).place(new MapObject(Type.CASTLE, new Cell(107, 104)))
                .place(new MapObject(Type.CASTLE, new Cell(103, 120)))
                .place(new MapObject(Type.CASTLE, new Cell(117, 122)));
        for (int x = 105; x <= 113; x++) {
            builder.road(new Cell(x, 109));
        }
        builder.road(new Cell(111, 110));
        for (int y = 111; y <= 114; y++) {
            builder.road(new Cell(110, y));
        }
        for (int step = 0; step <= 4; step++) {
            builder.road(new Cell(109 - step, 115 + step));
        }
        return new RoadGrid(builder.build());
    }

    private List<Cell> easternRoute() {
        var route = new ArrayList<Cell>();
        for (int y = 106; y <= 109; y++) {
            route.add(new Cell(108, y));
        }
        route.add(new Cell(109, 110));
        for (int y = 111; y <= 115; y++) {
            route.add(new Cell(110, y));
        }
        route.addAll(List.of(new Cell(109, 116), new Cell(108, 117), new Cell(107, 118),
                new Cell(107, 119), new Cell(107, 120), new Cell(108, 121)));
        for (int x = 109; x <= 116; x++) {
            route.add(new Cell(x, 122));
        }
        return route;
    }

    private WorldMapBuilder parallel(int first, int last) {
        var builder = new WorldMapBuilder(64).place(new MapObject(Type.CASTLE, new Cell(0, 0)))
                .place(new MapObject(Type.CASTLE, new Cell(11, 0)));
        for (int x = first; x <= last; x++) {
            builder.road(new Cell(x, 1));
        }
        return builder;
    }

    private List<Cell> lay(RoadGrid grid) {
        var route = IntStream.rangeClosed(2, 10).mapToObj(x -> grid.index(new Cell(x, 0))).toList();
        var change = new SharedRoads(grid).lay(route, new Link(0, 1, 18, 9, 0, 0));
        return change.stream().map(grid::cell).toList();
    }
}
