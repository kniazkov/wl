package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Сверяем тип и число на карте, в том числе между шагами одного приказа. */
final class MapStacksTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell FIELD = new Cell(5, 4);
    private static final Cell EAST = new Cell(6, 4);

    @Test
    void usesTheLastTypeInFormationRegardlessOfStrengthAndObserver() {
        var water = new Cell(8, 8);
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .terrain(water, Terrain.WATER).build();
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map, Map.of(HOME, CastleState.neutral(spec, 2)))
                .troops().add(TYPES.pegasus(), Owner.NEUTRAL, HOME).state()
                .troops().add(TYPES.cavalry(), Owner.NEUTRAL, HOME).state()
                .troops().add(TYPES.knight(), Side.RED, FIELD).state()
                .troops().add(TYPES.dragon(), Side.RED, FIELD).state()
                .troops().add(TYPES.ship(), Side.BLUE, water).state()
                .troops().add(TYPES.knight(), Side.BLUE, water).state();
        for (var side : List.of(Side.RED, Side.BLUE, Side.GREEN)) {
            var stacks = new MapStacks(new PositionInspection(world, side));
            check(stacks, HOME, TYPES.pegasus(), 2);
            check(stacks, FIELD, TYPES.knight(), 2);
            check(stacks, water, TYPES.ship(), 2);
        }
    }

    @Test
    void followsOnlyTheMovingUnitsThroughAFriendlyStackAndBackToTheCastle() {
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME)).build();
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED)))
                .troops().add(TYPES.knight(), Side.RED, HOME).state()
                .troops().add(TYPES.archer(), Side.RED, HOME).state()
                .troops().add(TYPES.archer(), Side.RED, HOME).state()
                .troops().add(TYPES.dragon(), Side.RED, FIELD).state();
        var view = new PositionInspection(world, Side.BLUE);
        var stacks = new MapStacks(view);
        var corner = new Cell(4, 4);
        var party = List.of(TYPES.archer(), TYPES.knight());
        var out = new Walk(Side.RED, HOME, party, List.of(FIELD, EAST));
        check(stacks, HOME, TYPES.knight(), 3);
        stacks.step(out, HOME, FIELD);
        check(stacks, HOME, TYPES.archer(), 1);
        check(stacks, FIELD, TYPES.knight(), 3);
        stacks.step(out, FIELD, EAST);
        check(stacks, FIELD, TYPES.dragon(), 1);
        check(stacks, EAST, TYPES.knight(), 2);
        var back = new Walk(Side.RED, EAST, party, List.of(FIELD, corner));
        stacks.step(back, EAST, FIELD);
        stacks.step(back, FIELD, corner);
        check(stacks, HOME, TYPES.knight(), 3);
        check(stacks, FIELD, TYPES.dragon(), 1);
        assertEquals(2, StreamSupport.stream(stacks.markers().spliterator(), false).count());
        check(new MapStacks(view), HOME, TYPES.knight(), 3);
    }

    private void check(MapStacks stacks, Cell cell, UnitType expected, int size) {
        StackMarker marker = StreamSupport.stream(stacks.markers().spliterator(), false)
                .filter(item -> item.origin().equals(cell)).findFirst().orElseThrow();
        assertSame(expected, stacks.leader(marker));
        assertEquals(size, marker.size());
        assertEquals(cell.equals(HOME), marker.garrison());
    }
}
