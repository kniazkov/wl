package com.kniazkov.war.generation.roads;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.generation.validation.Landmasses;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка пользы конкретного рейса, мостов и доступа к замкам по разные стороны гор. */
final class ShippingTest {
    private static final Cell START = new Cell(4, 5);

    @Test
    void shortRoadMakesTheOnlyCrossingUseless() {
        var builder = towns(new Cell(10, 5));
        for (int x = 6; x <= 9; x++) {
            builder.terrain(new Cell(x, 4), Terrain.WATER);
        }
        assertTrue(new CrossingBenefit(new RoadGrid(builder.build())).useful(START));
        for (int x = 6; x <= 9; x++) {
            builder.road(new Cell(x, 5));
        }
        assertFalse(new CrossingBenefit(new RoadGrid(builder.build())).useful(START));
    }

    @Test
    void tenStepsExhaustAPassengerButTheShipContinuesUnderTheBridge() {
        var builder = towns(new Cell(31, 5));
        for (int x = 6; x <= 29; x++) {
            builder.terrain(new Cell(x, 4), Terrain.RIVER);
        }
        builder.bridge(new Cell(18, 4));
        var grid = new RoadGrid(builder.build());
        var sailing = new Passage(grid);
        var walk = new Paths(grid.ground.length);
        for (int tile : grid.square(START)) {
            walk.offer(tile, -1, 0, 0);
        }
        sailing.sail(grid.map.shipExits(START), walk);
        assertEquals(2, sailing.time(grid.index(new Cell(6, 4))));
        assertEquals(12, sailing.time(grid.index(new Cell(16, 4))));
        assertEquals(12, sailing.time(grid.index(new Cell(26, 4))));
        assertEquals(13, sailing.time(grid.index(new Cell(27, 4))));
        sailing.unload(walk);
        assertEquals(14, walk.cost(grid.index(new Cell(17, 5))));
        assertEquals(12, walk.cost(grid.index(new Cell(18, 4))));
        assertTrue(new CrossingBenefit(grid).useful(START));
    }

    @Test
    void shipCanPickUpASoldierAtTheBridgeWithoutBoardingCost() {
        var builder = towns(new Cell(20, 5));
        for (int x = 6; x <= 18; x++) {
            builder.terrain(new Cell(x, 4), Terrain.RIVER);
        }
        var bridge = new Cell(10, 4);
        var grid = new RoadGrid(builder.bridge(bridge).build());
        var walk = new Paths(grid.ground.length);
        walk.offer(grid.index(bridge), -1, 5, 0);
        var sailing = new Passage(grid);
        sailing.sail(List.of(new Cell(6, 4)), walk);
        assertEquals(5, sailing.time(grid.index(bridge)));
        assertEquals(6, sailing.time(grid.index(new Cell(11, 4))));
    }

    @Test
    void aPondInsideAMountainValleyIsNotAnExit() {
        var target = new Cell(20, 5);
        var builder = towns(target).terrain(new Cell(6, 4), Terrain.WATER);
        for (int y = 0; y < 64; y++) {
            builder.terrain(new Cell(12, y), Terrain.MOUNTAINS);
        }
        var map = builder.build();
        var shores = new Shores(new RoadGrid(map), new Landmasses(map));
        assertTrue(shores.ports().isEmpty());
        assertTrue(shores.requiresFlight(START));
        for (int x = 6; x <= 19; x++) {
            builder.terrain(new Cell(x, 4), Terrain.WATER);
        }
        map = builder.build();
        shores = new Shores(new RoadGrid(map), new Landmasses(map));
        assertEquals(Set.of(START, target), shores.ports());
        assertFalse(shores.requiresFlight(START));
        assertFalse(shores.requiresFlight(target));
    }

    private WorldMapBuilder towns(Cell target) {
        return new WorldMapBuilder(64).place(new MapObject(Type.CASTLE, START))
                .place(new MapObject(Type.CASTLE, target));
    }
}
