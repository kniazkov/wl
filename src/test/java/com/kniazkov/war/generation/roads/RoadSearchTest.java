package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Маршрут между стенами и настоящие переправы через разные виды воды. */
final class RoadSearchTest {
    @Test
    void singleTileSharedByTwoCastlesIsChargedOnlyOnce() {
        var grid = grid(new WorldMapBuilder(64), 13);
        var search = new RoadSearch(grid, new SplittableRandom(1L));
        var path = search.route(0, 1, 2, true);
        assertEquals(1, path.size());
        assertEquals(2, search.paths.cost(path.getFirst()));
        assertEquals(12, grid.cell(path.getFirst()).x());
    }

    @Test
    void spearmanChoosesCheaperDetourAroundForestAndCannotCrossSpecialSites() {
        var map = new WorldMapBuilder(64);
        for (int y = 7; y <= 14; y++) {
            map.terrain(new Cell(16, y), Terrain.FOREST);
        }
        map.place(new MapObject(Type.RUINS, new Cell(14, 9)));
        map.place(new MapObject(Type.TEMPLE, new Cell(14, 10)));
        map.place(new MapObject(Type.LIBRARY, new Cell(14, 11)));
        var grid = grid(map, 22);
        var search = new RoadSearch(grid, new SplittableRandom(1L));
        var path = search.route(0, 1, 40, true);
        assertFalse(path.isEmpty());
        for (int tile : path) {
            assertTrue(grid.map.objectAt(grid.cell(tile)).isEmpty());
            assertEquals(Terrain.PLAIN, grid.map.terrain(grid.cell(tile)));
        }
        assertEquals(path.size() * 2, search.paths.cost(path.getLast()));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void bridgeSpansWholeRiverAndBothBanksAreRoads(int width) {
        var grid = grid(strip(Terrain.RIVER, width), 24);
        var search = new RoadSearch(grid, new SplittableRandom(9L));
        assertTrue(search.route(0, 1, 200, false).isEmpty());
        var path = search.route(0, 1, 200, true);
        assertFalse(path.isEmpty());
        assertEquals(width, path.stream().filter(i -> grid.river[i]).count());
        assertEquals(2 * path.size() - width, search.paths.cost(path.getLast()));
        for (int i : path) {
            grid.roads[i] = true;
        }
        var result = grid.snapshot();
        for (int i : path) {
            var cell = grid.cell(i);
            assertTrue(result.hasGround(cell));
            assertTrue(result.hasRoad(cell));
            assertEquals(grid.river[i], result.hasBridge(cell));
            assertEquals(grid.river[i], result.waterway(cell));
        }
        assertEquals(path, search.route(0, 1, 200, false));
    }

    @Test
    void neitherThreeTileRiverNorOneTileSeaCanBecomeABridge() {
        for (var barrier : List.of(strip(Terrain.RIVER, 3), strip(Terrain.WATER, 1), strip(Terrain.MOUNTAINS, 1))) {
            var grid = grid(barrier, 24);
            var search = new RoadSearch(grid, new SplittableRandom(45L));
            assertTrue(search.route(0, 1, Integer.MAX_VALUE, true).isEmpty());
        }
    }

    @Test
    void plannedCrossingsDoNotOscillateAlongARiver() {
        var grid = grid(strip(Terrain.RIVER, 1), 24);
        var sites = new Crossings(grid, new SplittableRandom(1L));
        int last = -10;
        for (int y = 0; y < grid.map.size(); y++) {
            int tile = grid.index(new Cell(17, y));
            assertFalse(sites.allows(tile, grid.stride + 1));
            if (sites.allows(tile, 1)) {
                assertTrue(y - last > 5);
                last = y;
            }
        }
        assertTrue(last >= 0);
    }

    @Test
    void noWrappingAtTheCoastOrAtTheMapBoundary() {
        var grid = grid(strip(Terrain.WATER, 1), 24);
        var search = new RoadSearch(grid, new SplittableRandom(42L));
        search.scan(0, Integer.MAX_VALUE, true);
        assertEquals(Integer.MAX_VALUE, search.paths.cost(grid.index(new Cell(63, 10))));
        assertEquals(2, search.paths.cost(grid.index(new Cell(9, 9))));
    }

    private WorldMapBuilder strip(Terrain terrain, int width) {
        var map = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int offset = 0; offset < width; offset++) {
                map.terrain(new Cell(17 + offset, y), terrain);
            }
        }
        return map;
    }

    private RoadGrid grid(WorldMapBuilder builder, int x) {
        builder.place(new MapObject(Type.CASTLE, new Cell(10, 10)));
        builder.place(new MapObject(Type.CASTLE, new Cell(x, 10)));
        return new RoadGrid(builder.build());
    }
}
