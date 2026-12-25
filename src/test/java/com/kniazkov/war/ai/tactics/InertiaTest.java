package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.MarchStage;
import com.kniazkov.war.core.view.MarchStage.Leg;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Решение при неизменных оценках целей и разном фактическом состоянии похода. */
final class InertiaTest {
    private static final Cell WEST = new Cell(10, 16);
    private static final Cell EAST = new Cell(21, 16);
    private static final Cell SOUTH = new Cell(36, 36);
    private static final Cell FORCE = new Cell(16, 16);
    private static final Cell WING = new Cell(36, 40);
    private static final Cell START = new Cell(19, 16);
    private static final MarchStage ACTIVE = new MarchStage(1, 3, List.of(new Leg(START, WEST)));
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void keepsTheBoundaryWithoutCountingAnIndependentFront() {
        assertTrue(Inertia.within(20.4, 20, 10));
        assertTrue(Inertia.within(20.5, 20, 10));
        assertFalse(Inertia.within(20.6, 20, 10));
        assertFalse(Inertia.within(50.6, 50, 40));
        assertTrue(Inertia.within(-1.5, -2, -12));
        assertFalse(Inertia.within(10, 10, 10));
    }

    @Test
    void comparesWithTheOriginalWinnerAndOnlyWhileOnSchedule() {
        var active = position(2, ACTIVE, false);
        assertInstanceOf(FieldCommand.Continue.class, choose(active, 10.5, 10).command());
        assertEquals(Optional.of(EAST), choose(active, 10.51, 10).destination());
        assertEquals(Optional.of(EAST), choose(position(3, ACTIVE, false), 10.1, 10).destination());
        assertEquals(Optional.of(EAST), choose(position(4, ACTIVE, false), 10.1, 10).destination());
        assertEquals(Optional.of(EAST), choose(position(2, ACTIVE, true), 10.1, 10).destination());
    }

    @Test
    void noProtectionForAnUnstartedAssignmentOrAgainstAnImmediateAttack() {
        var fresh = position(2, null, false);
        assertEquals(Optional.of(EAST), choose(fresh, 10.1, 10).destination());
        assertEquals(Optional.of(EAST), choose(position(2, ACTIVE, false), 10.1, 6).destination());
    }

    @Test
    void evaluatesLongMarchOutsideTheTwoFrontSearch() {
        var position = position(2, ACTIVE, false);
        var column = column(position);
        var follow = new Proposal(column, WEST, 10, 1, 10);
        var farther = new Proposal(column, SOUTH, 10.5, 1, 40);
        var fronts = new Fronts(position, new Defense(position));
        assertEquals(Optional.of(WEST), fronts.choose(List.of(farther, follow)).orElseThrow().destination());
    }

    @Test
    void secondFrontCannotSubsidizeAChangeOrBeUsedTwice() {
        var position = position(2, ACTIVE, false);
        var wing = Company.of(WING, position.troops(WING), Optional.empty());
        var other = new Proposal(wing, SOUTH, 9, 1, 6);
        assertEquals(Optional.of(WEST), choose(position, 10.5, 10, other).destination());
        assertEquals(Optional.of(EAST), choose(position, 10.6, 10, other).destination());
        var same = new Proposal(wing, WEST, 9, 1, 6);
        assertEquals(Optional.of(EAST), choose(position, 10.1, 10, same).destination());
    }

    @Test
    void preventsAThirdFruitlessCircuitButAllowsAnAttackAndABlockedRoute() {
        var loop = new MarchStage(5, 7, List.of(new Leg(FORCE, EAST), new Leg(START, WEST),
                new Leg(FORCE, EAST), new Leg(START, WEST)));
        var position = position(6, loop, false);
        assertEquals(Optional.of(WEST), choose(position, 20, 10).destination());
        assertEquals(Optional.of(EAST), choose(position, 20, 6).destination());
        assertEquals(Optional.of(EAST), choose(position(6, loop, true), 20, 10).destination());
    }

    private Tactics.Action choose(Position position, double score, int distance, Proposal... others) {
        var column = column(position);
        var plans = new ArrayList<>(List.of(others));
        plans.add(new Proposal(column, WEST, 10, 1, 10));
        plans.add(new Proposal(column, EAST, score, 1, distance));
        return new Fronts(position, new Defense(position)).choose(plans).orElseThrow();
    }

    private Company column(Position position) {
        var troops = position.troops(FORCE);
        var path = List.of(FORCE, new Cell(15, 16), new Cell(14, 16), new Cell(13, 16), new Cell(12, 16), WEST);
        var order = new MoveOrder(1, Side.RED, Set.of(troops.getFirst().id()), path, 1);
        return Company.of(FORCE, troops, Optional.of(order));
    }

    private Position position(int round, MarchStage stage, boolean blocked) {
        var builder = new WorldMapBuilder(64);
        var home = new Cell(2, 2);
        for (var site : List.of(home, WEST, EAST, SOUTH)) {
            builder.place(new MapObject(MapObject.Type.CASTLE, site));
        }
        var map = builder.build();
        var spec = new CastleSpec(35, List.of(TYPES.cavalry()));
        var enemy = CastleState.starting(spec, Side.BLUE);
        var castles = Map.of(home, CastleState.starting(spec, Side.RED), WEST, enemy, EAST, enemy, SOUTH, enemy);
        var world = new WorldState(map, castles).troops().add(TYPES.catapult(), Side.RED, FORCE).state();
        world = world.troops().add(TYPES.archer(), Side.RED, WING).state();
        if (blocked) {
            world = world.troops().add(TYPES.spearman(), Side.BLUE, new Cell(15, 16)).state();
        }
        var campaign = new Campaign(Map.of(), round, Treasury.EMPTY, stage == null ? Map.of() : Map.of(1L, stage));
        return new Position(new DistanceAtlas(map, 2), new PositionInspection(world, Side.RED), campaign);
    }
}
