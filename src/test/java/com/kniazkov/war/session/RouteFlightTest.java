package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.RoutePredictionTest.compare;
import static com.kniazkov.war.session.RoutePredictionTest.predict;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P03.2: опора в каждом промежуточном стеке и после нового выделения. */
final class RouteFlightTest {
    private static final Cell RIDGE = new Cell(11, 10);
    private static final Cell TARGET = new Cell(12, 10);

    @Test
    void p032TwoMountedKnightsMustBypassTheMountainEvenWithoutStopping() {
        var map = Orders.map().terrain(RIDGE, Terrain.MOUNTAINS).build();
        var knight = new WorldState(map, Orders.castles()).troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var griffin = knight.state().troops().add(TYPES.griffin(), Side.RED, Orders.FIELD);
        var mount = griffin.state().troops().add(TYPES.griffin(), Side.RED, RIDGE);
        var guards = mount.state().troops().add(TYPES.griffin(), Side.BLUE, new Cell(11, 9));
        var second = guards.state().troops().add(TYPES.griffin(), Side.BLUE, new Cell(11, 11));
        var pair = second.state().troops().add(TYPES.knight(), Side.RED, RIDGE);
        var two = Orders.start(pair.state());
        var bypass = compare(two, TARGET, knight.id(), griffin.id());
        assertFalse(bypass.path().contains(RIDGE));
        assertTrue(bypass.path().size() > 2);
        assertEquals(Status.UNREACHABLE,
                predict(two, Orders.FIELD, RIDGE, Set.of(knight.id(), griffin.id())).status());
        var single = Orders.start(second.state());
        var direct = compare(single, TARGET, knight.id(), griffin.id());
        assertEquals(2, direct.path().size());
        assertEquals(RIDGE, direct.path().getFirst());
    }

    @Test
    void landingWithOneMountAllowsReselectionButNeverLeavesTheKnightUnsupported() {
        var map = Orders.map().terrain(RIDGE, Terrain.MOUNTAINS).build();
        var knight = new WorldState(map, Orders.castles()).troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var first = knight.state().troops().add(TYPES.griffin(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(TYPES.griffin(), Side.RED, RIDGE);
        var game = Orders.start(second.state());
        var meeting = Orders.apply(game, Orders.to(RIDGE, knight.id(), first.id()));
        assertEquals(Status.UNREACHABLE, predict(meeting, RIDGE, TARGET, Set.of(first.id(), second.id())).status());
        var next = compare(meeting, TARGET, knight.id(), second.id());
        assertEquals(8, next.lastStep().orElseThrow().after().get(knight.id()));
        assertEquals(14, next.lastStep().orElseThrow().after().get(second.id()));
    }

    @Test
    void exhaustedPassengerDoesNotDelayItsFlyerButCannotAttack() {
        var map = Orders.map().terrain(RIDGE, Terrain.MOUNTAINS).build();
        var knight = new WorldState(map, Orders.castles()).troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var griffin = knight.state().troops().add(TYPES.griffin(), Side.RED, Orders.FIELD);
        var enemy = new Cell(10, 11);
        var defender = griffin.state().troops().add(TYPES.spearman(), Side.BLUE, enemy);
        var base = Orders.start(defender.state());
        var game = base.pickups().afterEvent(Side.RED, base.world().withRemainingMovement(knight.id(), 0),
                List.of());
        var forecast = compare(game, RIDGE, knight.id(), griffin.id());
        assertEquals(0, forecast.lastStep().orElseThrow().after().get(knight.id()));
        assertEquals(14, forecast.lastStep().orElseThrow().after().get(griffin.id()));
        assertEquals(0, forecast.arrival().orElseThrow().round());
        var attack = predict(game, Orders.FIELD, enemy, Set.of(knight.id(), griffin.id()));
        assertEquals(1, attack.arrival().orElseThrow().round());
        var awaiting = Orders.apply(game, Orders.to(enemy, knight.id(), griffin.id()));
        assertEquals(game.snapshot().random().combat(), awaiting.snapshot().random().combat());
        assertEquals(enemy, awaiting.world().troops().location(defender.id()).orElseThrow());
    }
}
