package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.distance.TacticalRoutes;
import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Достижимость целей с учётом последнего боя и занятого прохода. */
final class TacticalRoutesTest {
    private static final Cell PASS = new Cell(20, 28);
    private static final Cell START = new Cell(9, 28);

    @Test
    void reservesTwoPointsForTheAssault() {
        var routes = routes(corridor());
        var early = routes.find(START, Side.RED, MovementProfile.LAND, 1, 20, false);
        assertTrue(early.contains(new Arrival(ENEMY, 20)));
        var late = new Cell(8, 28);
        var now = routes.find(late, Side.RED, MovementProfile.LAND, 1, 20, false);
        assertFalse(now.stream().anyMatch(a -> a.cell().equals(ENEMY)));
        var later = routes.find(late, Side.RED, MovementProfile.LAND, 1, 20, true);
        assertTrue(later.contains(new Arrival(ENEMY, 21)));
    }

    @Test
    void doesNotCarryOneUnusedPointOverToTheNextAssault() {
        var routes = routes(corridor());
        var late = new Cell(8, 28);
        var next = routes.twoTurns(late, Side.RED, MovementProfile.LAND, 1, 20);
        assertTrue(next.contains(new Arrival(ENEMY, 22)));
        assertFalse(next.contains(new Arrival(ENEMY, 21)));
        var exact = routes.twoTurns(START, Side.RED, MovementProfile.LAND, 1, 10);
        assertTrue(exact.contains(new Arrival(ENEMY, 20)));
    }

    @Test
    void thirdMarchAlsoLosesTheLastPointIfTheAssaultNeedsTwo() {
        var path = routes(corridor());
        var start = new Cell(10, 28);
        assertTrue(path.firstCastle(start, Side.RED, MovementProfile.LAND, 6, 3).isEmpty());
        var target = path.firstCastle(start, Side.RED, MovementProfile.LAND, 6, 4).orElseThrow();
        assertEquals(new Arrival(ENEMY, 20), target);
        assertFalse(path.within(start, Side.RED, MovementProfile.LAND, 1, 6, 3).contains(target));
        assertTrue(path.within(start, Side.RED, MovementProfile.LAND, 1, 6, 4).contains(target));
    }

    @Test
    void cannotMarchThroughEnemyEvenWhenLookingSeveralRoundsAhead() {
        var ambush = corridor().troops().add(Orders.TYPES.archer(), Side.BLUE, PASS);
        var routes = routes(ambush.state());
        assertTrue(routes.firstCastle(START, Side.RED, MovementProfile.LAND, 20, 10).isEmpty());
        var flight = routes.firstCastle(START, Side.RED, MovementProfile.FLIGHT, 20, 10);
        assertEquals(ENEMY, flight.orElseThrow().cell());
        var land = routes.find(START, Side.RED, MovementProfile.LAND, 1, 20, true);
        assertTrue(land.contains(new Arrival(PASS, 12)));
        assertFalse(land.stream().anyMatch(a -> a.cell().equals(ENEMY)));
        var air = routes.find(START, Side.RED, MovementProfile.FLIGHT, 1, 20, true);
        assertTrue(air.stream().anyMatch(a -> a.cell().equals(ENEMY)));
    }

    @Test
    void checksSpaceForTheWholePartyAtAFriendlyStack() {
        var world = corridor();
        for (int i = 0; i < 7; i++) {
            world = world.troops().add(Orders.TYPES.archer(), Side.RED, PASS).state();
        }
        var routes = routes(world);
        var alone = routes.find(START, Side.RED, MovementProfile.LAND, 1, 20, true);
        assertTrue(alone.contains(new Arrival(ENEMY, 20)));
        var together = routes.find(START, Side.RED, MovementProfile.LAND, 2, 20, true);
        assertFalse(together.stream().anyMatch(a -> a.cell().equals(ENEMY)));
    }

    @Test
    void searchesBeyondEightNeutralsForAnOpposingCastle() {
        var map = Orders.map();
        var towns = new HashMap<>(Orders.castles());
        for (int i = 0; i < 8; i++) {
            var site = new Cell(5 + (i % 4) * 3, 21 + i / 4 * 3);
            map.place(new MapObject(MapObject.Type.CASTLE, site));
            towns.put(site, CastleState.neutral(towns.get(ENEMY).spec(), 3));
        }
        var paths = routes(new WorldState(map.build(), towns));
        var campaign = paths.find(START, Side.RED, MovementProfile.LAND, 1, 12, true);
        assertTrue(campaign.stream().anyMatch(goal -> goal.cell().equals(ENEMY)));
    }

    @Test
    void clearingRuinsOpensThePassOnlyInTheNewPosition() {
        var map = Orders.map().place(new MapObject(MapObject.Type.RUINS, PASS));
        for (int y = 0; y < 64; y++) {
            if (y != PASS.y()) {
                map.terrain(new Cell(PASS.x(), y), Terrain.MOUNTAINS);
            }
        }
        var spec = new RuinsSpec(Orders.TYPES.wizard(), new GoldReward(1200));
        var world = new WorldState(map.build(), Orders.castles(), Map.of(PASS, spec));
        var atlas = new DistanceAtlas(world.map(), 4);
        var closed = atlas.routes(new PositionInspection(world, Side.RED));
        var open = atlas.routes(new PositionInspection(world.withRuinsTaken(PASS), Side.RED));
        var reachable = open.find(START, Side.RED, MovementProfile.LAND, 1, 20, true);
        assertTrue(reachable.stream().anyMatch(a -> a.cell().equals(ENEMY)));
        var blocked = closed.find(START, Side.RED, MovementProfile.LAND, 1, 20, true);
        assertFalse(blocked.stream().anyMatch(a -> a.cell().equals(ENEMY)));
        assertTrue(blocked.contains(new Arrival(PASS, 22)));
        assertFalse(open.find(START, Side.RED, MovementProfile.LAND, 1, 20, true)
                .stream().anyMatch(a -> a.cell().equals(PASS)));
    }

    @Test
    void openingOneRoadAddsBothAttacksButDoesNotOpenTheOrdinaryRoute() {
        var world = corridor().troops().add(Orders.TYPES.archer(), Side.BLUE, PASS).state();
        var paths = routes(world).march(START, Side.RED, MovementProfile.LAND, 3, 20);
        var choices = paths.through(PASS);
        assertEquals(1, choices.size());
        var path = choices.getFirst();
        assertEquals(12, path.battle());
        assertEquals(new Arrival(ENEMY, 21), path.castle());
        assertEquals(Integer.MAX_VALUE, path.detour());
        assertTrue(paths.through(ENEMY).isEmpty());
        assertTrue(paths.through(START).isEmpty());
        assertFalse(paths.goals().stream().anyMatch(a -> a.cell().equals(ENEMY)));
        assertEquals(choices, paths.through(PASS));
    }

    @Test
    void clearingTheFirstGapDoesNotRemoveAnotherArmyOrOverfillFriendlyStacks() {
        var map = Orders.map();
        var exit = new Cell(23, 28);
        for (int y = 0; y < 64; y++) {
            if (y != PASS.y()) {
                map.terrain(new Cell(PASS.x(), y), Terrain.MOUNTAINS);
                map.terrain(new Cell(exit.x(), y), Terrain.MOUNTAINS);
            }
        }
        var world = new WorldState(map.build(), Orders.castles());
        var guard = world.troops().add(Orders.TYPES.spearman(), Side.BLUE, PASS).state();
        var blocked = guard.troops().add(Orders.TYPES.archer(), Side.BLUE, exit).state();
        var paths = routes(blocked).march(START, Side.RED, MovementProfile.LAND, 1, 20);
        assertTrue(paths.through(PASS).isEmpty());
        assertTrue(paths.through(exit).isEmpty());
        var friend = guard.troops().add(Orders.TYPES.archer(), Side.RED, exit).state();
        assertTrue(routes(friend).march(START, Side.RED, MovementProfile.LAND, 8, 20).through(PASS).isEmpty());
        assertFalse(routes(friend).march(START, Side.RED, MovementProfile.LAND, 7, 20).through(PASS).isEmpty());
    }

    private WorldState corridor() {
        var map = Orders.map();
        for (int y = 0; y < 64; y++) {
            if (y != PASS.y()) {
                map.terrain(new Cell(PASS.x(), y), Terrain.WATER);
            }
        }
        for (int x = 8; x < ENEMY.x(); x++) {
            map.road(new Cell(x, 28));
        }
        return new WorldState(map.build(), Orders.castles());
    }

    private TacticalRoutes routes(WorldState world) {
        return new DistanceAtlas(world.map(), 4).routes(new PositionInspection(world, Side.RED));
    }
}
