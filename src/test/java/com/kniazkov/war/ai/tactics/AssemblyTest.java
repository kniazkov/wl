package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сбор в замке из нескольких отрядов с разными сроками подхода. */
final class AssemblyTest {
    private static final Cell HOME = new Cell(32, 32);
    private static final Cell NEAR = new Cell(29, 33);
    private static final Cell FAR = new Cell(52, 33);
    private static final Cell LATE = new Cell(0, 0);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void sendsTheLongerMarchFirstAndNeverCountsOneUnitTwice() {
        var world = add(world(), TYPES.cavalry(), FAR, 2);
        var position = position(add(world, TYPES.giant(), NEAR, 1));
        var pair = company(position, FAR);
        var single = Company.of(FAR, pair.units().subList(0, 1), Optional.empty());
        var base = company(position, HOME);
        var plan = new Assembly(position, base, List.of(base, company(position, NEAR), pair, single))
                .plan().orElseThrow();
        assertEquals(8, plan.force().ids().size());
        assertEquals(pair.ids(), plan.first().ids());
        assertEquals(3, plan.turns());
        assertEquals(HOME, plan.force().origin());
        assertTrue(plan.force().ids().containsAll(base.ids()));
    }

    @Test
    void unreachableMinotaursCannotDisplaceNearbyReinforcements() {
        var world = add(world(), TYPES.minotaur(), LATE, 3);
        var position = position(add(world, TYPES.giant(), NEAR, 3));
        var late = company(position, LATE);
        var near = company(position, NEAR);
        var base = company(position, HOME);
        assertTrue(new Assembly(position, base, List.of(late)).plan().isEmpty());
        var plan = new Assembly(position, base, List.of(late, near)).plan().orElseThrow();
        assertEquals(near.ids(), plan.first().ids());
        assertEquals(8, plan.force().units().size());
        assertEquals(1, plan.turns());
    }

    @Test
    void respectsCastleCapacityIncludingDefendersKeptBehind() {
        var world = add(world(), TYPES.archer(), HOME, 26);
        var position = position(add(world, TYPES.cavalry(), FAR, 2));
        var force = position.troops(HOME).stream().filter(unit -> unit.type() == TYPES.giant()).toList();
        var base = Company.of(HOME, force, Optional.empty());
        var plan = new Assembly(position, base, List.of(company(position, FAR))).plan().orElseThrow();
        assertEquals(6, plan.force().ids().size());
        assertEquals(1, plan.first().ids().size());
    }

    @Test
    void doesNotMoveAWholeArmyBetweenCastlesIfItWouldFightAlone() {
        var position = position(add(world(), TYPES.elephant(), FAR, 8));
        var moves = new Assembly(position, company(position, HOME), List.of(company(position, FAR)));
        assertFalse(moves.plan().isPresent());
    }

    private WorldState world() {
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME)).build();
        var spec = new CastleSpec(35, List.of(TYPES.giant()));
        var world = new WorldState(map, Map.of(HOME, CastleState.starting(spec, Side.RED)));
        return add(world, TYPES.giant(), HOME, 5);
    }

    private WorldState add(WorldState world, UnitType type, Cell cell, int count) {
        var updated = world;
        for (int n = 0; n < count; n++) {
            updated = updated.troops().add(type, Side.RED, cell).state();
        }
        return updated;
    }

    private Company company(Position position, Cell origin) {
        return Company.of(origin, position.troops(origin), Optional.empty());
    }

    private Position position(WorldState world) {
        return new Position(new DistanceAtlas(world.map(), 2), new PositionInspection(world, Side.RED));
    }
}
