package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.roads.Neighbors.Link;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Совместное использование дороги у самого края карты. */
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
