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
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.rules.movement.MovementAllowance;
import com.kniazkov.war.rules.movement.OrdinaryCell;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteGroup;
import com.kniazkov.war.rules.movement.RouteSchedule;
import com.kniazkov.war.rules.movement.TravelParty;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнение скалярных сроков с общим P03, полным фронтом P07 и обычными маршрутами. */
final class ScalarWalkTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell FROM = new Cell(6, 10);
    private static final Cell TO = new Cell(7, 10);
    private static final Cell FIRST = new Cell(15, 10);
    private static final Cell SECOND = new Cell(23, 10);
    private static final Cell RUIN = new Cell(11, 11);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void ordinaryGroundFlightRoadBridgeAndEveryTerrainMatchAdjacentSchedule() {
        for (var terrain : Terrain.values()) {
            var builder = map().terrain(TO, terrain);
            checkTerrain(builder, terrain);
            if (terrain == Terrain.RIVER) {
                checkTerrain(builder.bridge(TO), terrain);
            } else if (!terrain.water() && terrain != Terrain.MOUNTAINS) {
                checkTerrain(builder.road(TO), terrain);
            }
        }
    }

    private static void checkTerrain(WorldMapBuilder map, Terrain terrain) {
        for (var type : List.of(TYPES.spearman(), TYPES.archer(), TYPES.orc(), TYPES.catapult(), TYPES.griffin(),
                TYPES.knight())) {
            var added = world(map).troops().add(type, Side.RED, HOME);
            var board = board(added.state());
            var unit = board.unit(added.id());
            compareEdge(board, unit, terrain);
            if (type.canCarryBonuses()) {
                compareEdge(board, unit.withBonuses(List.of(Bonus.FLIGHT, Bonus.MOVEMENT)), terrain);
            }
        }
    }

    private static void compareEdge(FleetBoard board, Unit unit, Terrain terrain) {
        var profile = new TravelParty(board.catalog(), List.of(unit)).profile();
        int price = OrdinaryCell.price(board, unit, profile, TO);
        boolean independent = board.map().hasGround(TO) || unit.type().canFly()
                || unit.bonuses().contains(Bonus.FLIGHT);
        assertEquals(independent ? profile.entryCost(board.map(), TO).orElse(-1) : -1, price);
        if (price < 0) {
            return; // Непокрытая местность не объявляется проходимой быстрым правилом.
        }
        int full = MovementAllowance.full(unit, MovementAllowance.doubled(List.of(unit)));
        for (int points : List.of(0, 1, full, 2 * unit.type().movement())) {
            var moving = unit.withRemainingMovement(points);
            var position = new WalkBoard(board, HOME, FROM, List.of(moving), Set.of(unit.id()));
            var group = new RouteGroup(position, Side.RED, FROM, position.members());
            var forecast = new RouteSchedule(group).forecast(TO, List.of());
            assertEquals(RouteForecast.Status.REACHED, forecast.status(), terrain.toString());
            assertTrue(forecast.pauses().isEmpty());
            assertEquals(RouteForecast.Action.ENTER, forecast.lastStep().orElseThrow().action());
            assertEquals(points < price ? 1 : 0, forecast.arrival().orElseThrow().round());
            assertEquals(TravelParty.soloRemaining(points, full, price),
                    forecast.lastStep().orElseThrow().after().get(unit.id()));
        }
    }

    @Test
    void scalarDeadlinesMatchGeneralFrontierAcrossTerrainBonusesAndOccupancy() {
        for (var type : List.of(TYPES.spearman(), TYPES.archer(), TYPES.orc(), TYPES.catapult(), TYPES.griffin(),
                TYPES.knight())) {
            var added = world(map()).troops().add(type, Side.RED, HOME);
            var friend = added.state().troops().add(TYPES.knight(), Side.RED, FROM);
            var state = friend.state().withBonuses(friend.id(), List.of(Bonus.MOVEMENT))
                    .withRemainingMovement(added.id(), 1);
            compareBoth(state, added.id(), HOME, Set.of(FIRST, SECOND), Set.of());
            if (type.canCarryBonuses()) {
                compareBoth(state.withBonuses(added.id(), List.of(Bonus.FLIGHT)), added.id(), HOME,
                        Set.of(FIRST, SECOND), Set.of());
            }
        }
    }

    @Test
    void bagPauseGuardAndPassiveShipPreserveGeneralFallback() {
        var knight = world(map()).troops().add(TYPES.knight(), Side.RED, HOME);
        var dropper = knight.state().troops().add(TYPES.knight(), Side.RED, FROM);
        var bag = dropper.state().withBonuses(dropper.id(), List.of(Bonus.MOVEMENT))
                .bags().drop(Side.RED, dropper.id(), Set.of(0)).removeUnit(dropper.id());
        compareBoth(bag, knight.id(), HOME, Set.of(FIRST, SECOND), Set.of());
        var water = new Cell(8, 10);
        var ship = world(map().terrain(water, Terrain.WATER)).troops().add(TYPES.ship(), Side.RED, water);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, new Cell(7, 10));
        compareBoth(foot.state(), foot.id(), new Cell(7, 10), Set.of(FIRST, SECOND), Set.of());
        compareBoth(foot.state(), foot.id(), new Cell(7, 10), Set.of(FIRST, SECOND), Set.of(ship.id()));
    }

    @Test
    void carriedDoubledPointsAreNotDominatedByAnEarlierOrdinaryRefill() {
        var labels = new ScalarLabels(1, 24);
        assertTrue(labels.accept(0, 1, 0, 12));
        assertTrue(labels.accept(0, 20, 1, 12));
        assertFalse(labels.accept(0, 12, 1, 12));
        assertTrue(labels.known(0, 20, 1));
        assertTrue(labels.accept(0, 24, 0, 12));
        assertFalse(labels.known(0, 20, 1));
        assertFalse(labels.known(0, 1, 0));
    }

    @Test
    void scalarSearchHonorsOpeningCancellation() {
        var added = world(map()).troops().add(TYPES.spearman(), Side.RED, HOME);
        var board = board(added.state());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> TimedWalk.times(board,
                    new TimedWalk.Selection(HOME, Set.of(added.id()), 0, Set.of()), Set.of(FIRST)));
        } finally {
            Thread.interrupted();
        }
    }

    private static void compareBoth(WorldState state, UnitId unit, Cell origin, Set<Cell> targets,
                                    Set<UnitId> excluded) {
        var board = board(state);
        var selection = new TimedWalk.Selection(origin, Set.of(unit), 0, excluded);
        compare(board, selection, targets);
        board.refresh();
        compare(board, selection, targets);
    }

    private static void compare(FleetBoard board, TimedWalk.Selection selection, Set<Cell> targets) {
        Map<Cell, OptionalInt> expected = TimedWalk.generalTimes(board, selection, targets);
        assertEquals(expected, TimedWalk.times(board, selection, targets));
        for (var target : targets) {
            var walk = new TimedWalk(board, new TimedWalk.Request(selection.source(), target, selection.ids(), true,
                    selection.round(), selection.excluded())).search();
            assertEquals(walk.map(value -> OptionalInt.of(value.round())).orElseGet(OptionalInt::empty),
                    expected.get(target));
        }
    }

    private static FleetBoard board(WorldState world) {
        return new FleetBoard(new PositionInspection(world, Side.RED));
    }

    private static WorldMapBuilder map() {
        var builder = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                builder.terrain(new Cell(x, y), terrain(x, y));
            }
        }
        for (var origin : List.of(HOME, FIRST, SECOND)) {
            castle(builder, origin);
        }
        return builder.terrain(FROM, Terrain.PLAIN).terrain(new Cell(9, 10), Terrain.RIVER)
                .bridge(new Cell(9, 10)).place(new MapObject(MapObject.Type.RUINS, RUIN));
    }

    private static Terrain terrain(int x, int y) {
        if (x > 26 || y < 3 || y > 15) {
            return Terrain.MOUNTAINS;
        }
        return Terrain.values()[(x + y) % 4];
    }

    private static void castle(WorldMapBuilder map, Cell origin) {
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                map.terrain(new Cell(origin.x() + x, origin.y() + y), Terrain.PLAIN);
            }
        }
        map.place(new MapObject(MapObject.Type.CASTLE, origin));
    }

    private static WorldState world(WorldMapBuilder map) {
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        return new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                FIRST, CastleState.starting(spec, Side.BLUE), SECOND, CastleState.starting(spec, Side.CYAN)),
                Map.of(RUIN, new RuinsSpec(TYPES.wizard(), new GoldReward(1200))));
    }
}
