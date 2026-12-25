package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.AssaultFixtures.plan;
import static com.kniazkov.war.session.AssaultFixtures.run;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P07 получает срок законной атаки после морской перевозки и смены носителей P04–P06. */
final class AssaultTransportTest {
    @Test
    void exhaustedShipCannotPromiseAnEarlierAssaultAndExcludedShipIsUnavailable() {
        var goal = new Cell(12, 10);
        var start = new Cell(5, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = 5; x < 12; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, goal).troops().add(TYPES.ship(), Side.RED, start);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, start);
        var game = Orders.start(foot.state());
        var current = plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
        assertEquals(0, current.time().orElseThrow());
        assertTrue(current.sea().isPresent());
        assertEquals(Side.RED, run(game, current.best().orElseThrow(), 0, 0).world().castles().at(goal).owner());
        var tired = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(ship.id(), 0),
                List.of());
        var delayed = plan(tired, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
        assertEquals(1, delayed.time().orElseThrow());
        assertEquals(0, plan(tired, Set.of(foot.id()), goal, Moment.FULL_TURN, Set.of()).time().orElseThrow());
        assertTrue(plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of(ship.id())).time().isEmpty());
        assertEquals(Side.RED, run(tired, delayed.best().orElseThrow(), 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void aReservedShipCannotEvenBeUsedAsAStationaryTransferPoint() {
        var goal = new Cell(13, 10);
        var origin = new Cell(10, 10);
        var berth = new Cell(11, 10);
        var shore = new Cell(12, 10);
        var map = AssaultFixtures.mountains(goal).terrain(origin, Terrain.PLAIN)
                .terrain(berth, Terrain.WATER).terrain(shore, Terrain.PLAIN);
        var ship = AssaultFixtures.world(map, goal).troops().add(TYPES.ship(), Side.RED, berth);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state());
        assertEquals(0, plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of()).time().orElseThrow());
        assertTrue(plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of(ship.id())).time().isEmpty());
    }

    @Test
    void walksOntoShipAndLandsAtCastleOnlyWhenPassengersHaveTwoPoints() {
        var goal = new Cell(18, 10);
        var origin = new Cell(4, 10);
        var start = new Cell(5, 10);
        var map = AssaultFixtures.mountains(goal).terrain(origin, Terrain.PLAIN);
        for (int x = 5; x < 18; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, goal).troops().add(TYPES.ship(), Side.RED, start);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state());
        var result = plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
        assertTrue(result.direct().isEmpty());
        assertEquals(1, result.time().orElseThrow());
        var schedule = result.best().orElseThrow();
        assertEquals(com.kniazkov.war.rules.movement.RouteForecast.Action.BOARD, schedule.steps().getFirst().action());
        assertEquals(Side.RED, run(game, schedule, 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void shipApproachesTheBeachWhileTheInfantryIsStillMarching() {
        var goal = new Cell(31, 10);
        var origin = new Cell(2, 10);
        var start = new Cell(20, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = 2; x <= 12; x++) {
            map.terrain(new Cell(x, 10), Terrain.PLAIN);
        }
        for (int x = 13; x < 31; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, goal).troops().add(TYPES.ship(), Side.RED, start);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state());
        var tired = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(ship.id(), 0), List.of());
        var schedule = plan(tired, Set.of(foot.id()), goal, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(2, schedule.round());
        assertTrue(schedule.steps().stream().anyMatch(step -> step.round() == 0 && step.members().contains(foot.id())));
        assertTrue(schedule.steps().stream().anyMatch(step -> step.round() == 1 && step.members().contains(ship.id())));
        assertEquals(Side.RED, run(tired, schedule, 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void preparedShipChainIsOnlyCountedAfterTheActualDepartureRound() {
        var goal = new Cell(62, 10);
        var start = new Cell(1, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = 1; x < 62; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var first = AssaultFixtures.world(map, goal).troops().add(TYPES.ship(), Side.RED, start);
        var foot = first.state().troops().add(TYPES.spearman(), Side.RED, start);
        var second = foot.state().troops().add(TYPES.ship(), Side.RED, new Cell(22, 10));
        var third = second.state().troops().add(TYPES.ship(), Side.RED, new Cell(42, 10));
        var game = Orders.start(third.state());
        var tired = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(first.id(), 0), List.of());
        var result = plan(tired, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
        var schedule = result.best().orElseThrow();
        assertEquals(2, schedule.round());
        assertEquals(Set.of(first.id(), second.id(), third.id()), schedule.carriers());
        assertTrue(schedule.steps().stream().filter(step -> step.round() == 0)
                .noneMatch(step -> step.members().contains(foot.id())));
        assertEquals(Side.RED, run(tired, schedule, 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void aLongFinalFlightStillProducesAnActualWallPositionAndSeparateAttack() {
        var goal = new Cell(14, 10);
        var start = new Cell(10, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = 10; x < 14; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var griffin = AssaultFixtures.world(map, goal).troops().add(TYPES.griffin(), Side.RED, start);
        var knight = griffin.state().troops().add(TYPES.knight(), Side.RED, start);
        var game = Orders.start(knight.state());
        var schedule = plan(game, Set.of(knight.id()), goal, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(0, schedule.round());
        // По двум равноценным диагоналям можно подойти к разным клеткам той же стены.
        assertEquals(13, schedule.approach().x());
        assertTrue(schedule.approach().y() >= 9 && schedule.approach().y() <= 12);
        assertEquals(schedule.approach(), schedule.steps().getLast().from());
        assertEquals(4, schedule.steps().getLast().after().get(knight.id()));
        assertEquals(Side.RED, run(game, schedule, 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void knightTransferReachesTheAttackPositionEarlierButDoesNotAttackWithZeroPoints() {
        var goal = new Cell(17, 10);
        var start = new Cell(1, 10);
        var meeting = new Cell(9, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = 1; x < 17; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var griffin = AssaultFixtures.world(map, goal).troops().add(TYPES.griffin(), Side.RED, start);
        var knight = griffin.state().troops().add(TYPES.knight(), Side.RED, start);
        var second = knight.state().troops().add(TYPES.griffin(), Side.RED, meeting);
        var game = Orders.start(second.state());
        var result = plan(game, Set.of(knight.id()), goal, Moment.CURRENT, Set.of());
        assertEquals(1, result.time().orElseThrow());
        assertTrue(result.knight().isPresent());
        var schedule = result.best().orElseThrow();
        assertTrue(schedule.carriers().containsAll(Set.of(griffin.id(), second.id())));
        assertEquals(Side.RED, run(game, schedule, 0, 0).world().castles().at(goal).owner());
    }
}
