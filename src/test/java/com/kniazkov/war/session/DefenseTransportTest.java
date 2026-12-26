package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.DefensePass;
import com.kniazkov.war.ai.defense.DefenseQuery;
import com.kniazkov.war.ai.defense.Reinforcement.Status;
import com.kniazkov.war.ai.ferry.ArrivalPass;
import com.kniazkov.war.ai.ferry.ArrivalQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.DefenseFixtures.EAST;
import static com.kniazkov.war.session.DefenseFixtures.WEST;
import static com.kniazkov.war.session.DefenseFixtures.at;
import static com.kniazkov.war.session.DefenseFixtures.corridor;
import static com.kniazkov.war.session.DefenseFixtures.deadline;
import static com.kniazkov.war.session.DefenseFixtures.ids;
import static com.kniazkov.war.session.DefenseFixtures.option;
import static com.kniazkov.war.session.DefenseFixtures.query;
import static com.kniazkov.war.session.DefenseFixtures.report;
import static com.kniazkov.war.session.DefenseFixtures.reserve;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные пути P09 для морского подкрепления и снятия бойца из другого гарнизона. */
final class DefenseTransportTest {
    @Test
    void passengersReachTheirOwnCastleByShipWithoutAddingTheShipToItsGarrison() {
        var map = DefenseFixtures.map();
        var berth = new Cell(8, 10);
        for (int x = berth.x(); x < EAST.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = DefenseFixtures.world(map).troops().add(TYPES.ship(), Side.BLUE, berth);
        var a = ship.state().troops().add(TYPES.spearman(), Side.BLUE, berth);
        var b = a.state().troops().add(TYPES.spearman(), Side.BLUE, berth);
        var game = at(b.state(), 1, Side.BLUE);
        var group = reserve(berth, a.id(), b.id());
        var attack = deadline(EAST, 1, Side.BLACK);
        var input = query(game, Side.BLUE, List.of(attack), group);
        var choice = option(report(game, input), group, attack);
        assertEquals(Status.READY, choice.status());
        var forecast = DefensePass.INSTANCE.variant(input, List.of(choice)).orElseThrow();
        assertEquals(Set.of(a.id(), b.id()), ids(forecast, attack));
        var request = new ArrivalQuery(input.graph().facts(), berth, Set.of(a.id(), b.id()), EAST,
                Moment.CURRENT, Set.of());
        var schedule = ArrivalPass.INSTANCE.analyze(request).get(choice.route());
        assertTrue(schedule.carriers().contains(ship.id()));
        var current = game;
        for (var step : schedule.steps()) {
            assertEquals(0, step.round());
            current = Orders.apply(current, Side.BLUE, step.command());
        }
        assertEquals(ids(forecast, attack), ids(current, EAST));
        assertTrue(current.world().troops().location(ship.id()).filter(cell -> !cell.equals(EAST)).isPresent());
    }

    @Test
    void sendingReserveAwayFromAnotherCastleChangesItsDefendersOnlyAfterDeparture() {
        var foot = corridor().troops().add(TYPES.cavalry(), Side.BLUE, WEST);
        var guard = foot.state().troops().add(TYPES.spearman(), Side.BLUE, WEST);
        var game = at(guard.state(), 1, Side.RED);
        var before = deadline(WEST, 1, Side.RED);
        var after = deadline(WEST, 1, Side.BLACK);
        var attack = deadline(EAST, 1, Side.BLACK);
        var selection = reserve(WEST, foot.id());
        var input = query(game, Side.BLUE, List.of(before, after, attack), selection);
        var choice = option(report(game, input), selection, attack);
        assertEquals(Status.READY, choice.status());
        var variant = DefensePass.INSTANCE.variant(input, List.of(choice)).orElseThrow();
        assertEquals(Set.of(foot.id(), guard.id()), ids(variant, before));
        assertEquals(Set.of(guard.id()), ids(variant, after));
        assertEquals(Set.of(foot.id()), ids(variant, attack));
        var moved = Orders.apply(DefenseFixtures.end(game, Side.RED), Side.BLUE, Orders.to(EAST, foot.id()));
        assertEquals(ids(variant, after), ids(moved, WEST));
        assertEquals(ids(variant, attack), ids(moved, EAST));
    }

    @Test
    void neutralGarrisonOnlyContainsVisibleInitialDefenders() {
        var map = DefenseFixtures.map();
        var neutral = new Cell(40, 40);
        map.terrain(neutral, Terrain.PLAIN).terrain(new Cell(41, 40), Terrain.PLAIN)
                .terrain(new Cell(40, 41), Terrain.PLAIN).terrain(new Cell(41, 41), Terrain.PLAIN)
                .place(new MapObject(MapObject.Type.CASTLE, neutral));
        var towns = new HashMap<Cell, CastleState>();
        var known = DefenseFixtures.world(DefenseFixtures.map());
        for (var cell : List.of(WEST, EAST, DefenseFixtures.RED, DefenseFixtures.BLACK)) {
            towns.put(cell, known.castles().at(cell));
        }
        towns.put(neutral, CastleState.neutral(new CastleSpec(35, List.of(TYPES.archer())), 1));
        var foot = new WorldState(map.build(), towns).troops().add(TYPES.archer(), Owner.NEUTRAL, neutral);
        var game = at(foot.state(), 1, Side.RED);
        var attack = deadline(neutral, 1, Side.RED);
        var graph = query(game, Side.RED, List.of()).graph();
        var input = DefenseQuery.from(graph, Owner.NEUTRAL, List.of(attack));
        var result = report(game, input);
        assertTrue(result.options().isEmpty());
        var unit = result.baseline().garrisons().getFirst().defenders().getFirst();
        assertEquals(new FighterRef.Visible(neutral, 0, TYPES.archer()), unit.fighter());
        assertEquals(TYPES.archer().strength(), unit.strength());
    }
}
