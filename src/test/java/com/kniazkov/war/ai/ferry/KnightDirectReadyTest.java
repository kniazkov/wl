package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сверяет готовый участок и все частичные остановки с прежним повторным расчётом того же пути. */
final class KnightDirectReadyTest {
    private static final Cell HOME = new Cell(2, 2);
    private static final Cell ENEMY = new Cell(40, 10);
    private static final Cell START = new Cell(7, 10);
    private static final Cell NEAR = new Cell(10, 12);
    private static final Cell FAR = new Cell(34, 13);
    private static final Cell RUIN = new Cell(10, 9);
    private static final Cell BLOCKED = new Cell(11, 13);
    private static final Cell SHORE = new Cell(20, 10);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void equalPathReadyAndLongPartialRoutesKeepAllStepsAndRemainingPoints() {
        var knight = world(false).troops().add(TYPES.knight(), Side.RED, START);
        for (int remaining : List.of(0, 1, TYPES.knight().movement())) {
            var state = knight.state().withRemainingMovement(knight.id(), remaining);
            var ready = compare(state, knight.id(), knight.id(), NEAR).orElseThrow();
            var longTrip = compare(state, knight.id(), knight.id(), FAR).orElseThrow();
            assertTrue(longTrip.arrivalRound() > 0);
            assertTrue(longTrip.steps().size() > 1);
            assertEquals(NEAR, ready.steps().getLast().to());
            assertEquals(Action.ATTACK, compare(state, knight.id(), knight.id(), ENEMY)
                    .orElseThrow().steps().getLast().action());
        }
    }

    @Test
    void mountedFlightUsesTheSameWitnessRegardlessOfBonusAndTerrain() {
        var knight = world(true).troops().add(TYPES.knight(), Side.RED, new Cell(7, 9));
        var mount = knight.state().troops().add(TYPES.griffin(), Side.RED, new Cell(7, 9));
        var ready = compare(mount.state(), knight.id(), mount.id(), SHORE).orElseThrow();
        assertEquals(Set.of(knight.id(), mount.id()), ready.steps().getLast().members());
        var flying = mount.state().withBonuses(knight.id(), List.of(Bonus.FLIGHT));
        assertTrue(compare(flying, knight.id(), knight.id(), SHORE).isPresent());
    }

    @Test
    void shipKeepsExactPassengerLandAndDepartureRoutes() {
        var ship = world(true).troops().add(TYPES.ship(), Side.RED, START);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, START);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, START);
        var result = compare(foot.state(), knight.id(), ship.id(), SHORE).orElseThrow();
        assertEquals(Action.LAND, result.steps().getLast().action());
        assertTrue(result.steps().getFirst().members().containsAll(Set.of(ship.id(), knight.id(), foot.id())));
    }

    @Test
    void guardedRuinAndOccupiedUnreachableTargetRetainTheSameLegality() {
        var knight = world(false).troops().add(TYPES.knight(), Side.RED, START);
        var guarded = compare(knight.state(), knight.id(), knight.id(), RUIN).orElseThrow();
        assertEquals(Action.EXPLORE, guarded.steps().getLast().action());
        var full = knight.state();
        for (int count = 0; count < 8; count++) {
            full = full.troops().add(TYPES.spearman(), Side.RED, BLOCKED).state();
        }
        assertTrue(compare(full, knight.id(), knight.id(), BLOCKED).isEmpty());
        var inaccessible = world(true).troops().add(TYPES.knight(), Side.RED, new Cell(7, 9));
        assertTrue(compare(inaccessible.state(), inaccessible.id(), inaccessible.id(), new Cell(12, 10)).isEmpty());
    }

    @Test
    void cancellationBetweenForecastAndReadyApplicationDoesNotMutateProjection() {
        var knight = world(false).troops().add(TYPES.knight(), Side.RED, START);
        var projection = projection(knight.state(), knight.id(), knight.id(), NEAR);
        var group = Set.of(knight.id());
        var route = projection.route(group, NEAR);
        assertTrue(FleetProjection.ready(route));
        try {
            Thread.currentThread().interrupt();
            assertThrows(CancellationException.class,
                    () -> projection.applyReady(knight.id(), group, NEAR, false, true, route));
        } finally {
            Thread.interrupted();
        }
        assertEquals(START, projection.location(knight.id()));
        assertEquals(TYPES.knight().movement(), projection.board.unit(knight.id()).remainingMovement());
        assertTrue(projection.steps.isEmpty());
        assertFalse(projection.board.units(START).isEmpty());
    }

    @Test
    void memoCopiesReuseExactWitnessButNeverAcrossIndependentRoots() {
        var knight = world(false).troops().add(TYPES.knight(), Side.RED, START);
        var flyer = knight.state().troops().add(TYPES.griffin(), Side.RED, START);
        var view = new PositionInspection(flyer.state(), Side.RED);
        var members = Set.of(knight.id(), flyer.id());
        var memo = new FleetBoard(view, true);
        var raw = new FleetBoard(view);
        var geometry = memo.canonicalGeometry().orElseThrow();
        assertSame(geometry, raw.canonicalGeometry().orElseThrow());
        assertSame(geometry, memo.copy().canonicalGeometry().orElseThrow());
        assertTrue(memo.uniformWorkspaces().isEmpty());
        assertTrue(raw.uniformWorkspaces().isEmpty());
        for (var target : List.of(NEAR, FAR, ENEMY, RUIN)) {
            var route = memo.route(members, target);
            assertEquals(raw.route(members, target), route);
            assertSame(route, memo.copy().route(members, target));
            assertNotSame(route, new FleetBoard(view, true).route(members, target));
        }
        compareMoved(memo.copy(), raw.copy(), knight.id(), flyer.id());
        memo.discardMemo();
        assertNotSame(memo.route(members, FAR), memo.route(members, FAR));
    }

    @Test
    void workspaceReuseIsLimitedToLargeMapAndIsSharedOnlyWithinProjection() {
        for (int size : List.of(64, 128, 256)) {
            var unit = world(false, size).troops().add(TYPES.knight(), Side.RED, START);
            var view = new PositionInspection(unit.state(), Side.RED);
            var raw = new FleetBoard(view);
            var reused = new FleetBoard(view, 2);
            assertTrue(raw.uniformWorkspaces().isEmpty());
            if (size == 256) {
                assertSame(reused.uniformWorkspaces().orElseThrow(), reused.copy().uniformWorkspaces().orElseThrow());
                assertNotEquals(reused.uniformWorkspaces(), new FleetBoard(view, 2).uniformWorkspaces());
            } else {
                assertTrue(reused.uniformWorkspaces().isEmpty());
            }
            var members = Set.of(unit.id());
            assertEquals(raw.route(members, FAR), reused.route(members, FAR));
            reused.discardMemo();
            assertEquals(raw.route(members, NEAR), reused.route(members, NEAR));
        }
    }

    private static void compareMoved(FleetBoard memo, FleetBoard raw, UnitId knight, UnitId flyer) {
        var members = Set.of(knight, flyer);
        var initial = memo.route(members, FAR);
        for (var board : List.of(memo, raw)) {
            board.move(START, NEAR, members, Map.of(knight, 1, flyer, 2));
        }
        var moved = memo.route(members, FAR);
        assertEquals(raw.route(members, FAR), moved);
        assertNotSame(initial, moved);
        assertSame(moved, memo.copy().route(members, FAR));
        memo.refresh();
        raw.refresh();
        assertEquals(raw.route(members, FAR), memo.route(members, FAR));
        assertEquals(raw.route(Set.of(knight), ENEMY), memo.route(Set.of(knight), ENEMY));
    }

    private static Optional<KnightSchedule> compare(WorldState world, UnitId knight, UnitId carrier,
                                                              Cell target) {
        var source = projection(world, knight, carrier, target);
        var expected = new LegacyKnightDirect(target).complete(source, carrier);
        var actual = new KnightDirect(target).complete(source, carrier);
        assertEquals(expected, actual);
        assertEquals(world.troops().location(knight).orElseThrow(), source.location(knight));
        assertEquals(world.unit(knight).orElseThrow(), source.board.unit(knight));
        assertTrue(source.steps.isEmpty());
        return actual;
    }

    private static KnightProjection projection(WorldState world, UnitId knight, UnitId carrier, Cell target) {
        return new KnightProjection(new KnightJourney(new PositionInspection(world, Side.RED), knight,
                carrier, target, 0, Set.of()));
    }

    private static WorldState world(boolean water) {
        return world(water, 64);
    }

    private static WorldState world(boolean water, int size) {
        var map = new WorldMapBuilder(size);
        if (water) {
            for (int x = 7; x < SHORE.x(); x++) {
                map.terrain(new Cell(x, START.y()), Terrain.WATER);
            }
        }
        map.place(new MapObject(MapObject.Type.CASTLE, HOME));
        map.place(new MapObject(MapObject.Type.CASTLE, ENEMY));
        map.place(new MapObject(MapObject.Type.RUINS, RUIN));
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        return new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)), Map.of(RUIN,
                    new RuinsSpec(TYPES.wizard(), new GoldReward(1200))));
    }
}
