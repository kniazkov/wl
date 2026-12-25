package com.kniazkov.war.rules.movement;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Срок зависит от порядка шагов и остатков отдельных воинов. */
final class TravelTimeTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell WOOD = new Cell(2, 1);
    private static final Cell END = new Cell(3, 1);

    @Test
    void unusablePointsBeforeTheForestAndTheFinalActionCostTwoRefreshes() {
        var map = new WorldMapBuilder(64).terrain(WOOD, Terrain.FOREST).build();
        var catapult = new Unit(new UnitId(1), TYPES.catapult(), Side.RED).withRemainingMovement(5);
        var route = List.of(new Cell(1, 1), WOOD, END);
        var order = new MoveOrder(1, Side.RED, Set.of(catapult.id()), route, 1);
        assertEquals(OptionalInt.of(2), TravelTime.delay(map, TYPES, List.of(catapult), order, true));
        var blocked = new WorldMapBuilder(64).terrain(WOOD, Terrain.MOUNTAINS).build();
        assertTrue(TravelTime.delay(blocked, TYPES, List.of(catapult), order, true).isEmpty());
    }

    @Test
    void carriedKnightCanTravelButNeedsHisOwnPointsToFight() {
        var knight = new Unit(new UnitId(1), TYPES.knight(), Side.RED).withRemainingMovement(2);
        var mount = new Unit(new UnitId(2), TYPES.griffin(), Side.RED);
        var together = List.of(knight, mount);
        var map = new WorldMapBuilder(64).build();
        var order = new MoveOrder(1, Side.RED, Set.of(knight.id(), mount.id()), List.of(WOOD, END), 0);
        assertEquals(OptionalInt.of(0), TravelTime.delay(map, TYPES, together, order, false));
        assertEquals(OptionalInt.of(1), TravelTime.delay(map, TYPES, together, order, true));
    }
}
