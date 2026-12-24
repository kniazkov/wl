package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Continue;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Маршруты отрядов и безопасные остановки в одной очереди. */
final class MovementTest {
    @Test
    void refusesInvalidTargetsAndMixedOwnershipWithoutReplacingExistingOrders() {
        var game = SessionScenario.orders(Side.RED);
        var orders = game.world().snapshot().orders().queue(Side.RED);
        var id = orders.getFirst().members().iterator().next();
        Orders.reject(game, Side.BLUE, Go.INSTANCE, RejectionReason.WRONG_SIDE);
        Orders.reject(game, Side.RED, Orders.to(new Cell(-1, 0), id), RejectionReason.INVALID_TARGET);
        var other = game.world().troops().add(Orders.TYPES.archer(), Side.BLUE, Orders.ENEMY);
        var updated = game.pickups().afterEvent(Side.RED, other.state(), List.of());
        Orders.reject(updated, Side.RED, new Dismiss(Set.of(id, other.id())), RejectionReason.INVALID_SELECTION);
        Orders.reject(updated, Side.RED, Orders.to(Orders.HOME, id, other.id()), RejectionReason.INVALID_SELECTION);
        var single = Orders.apply(updated, new Continue(id));
        assertEquals(orders.getFirst().destination(), single.world().troops().location(id).orElseThrow());
        assertEquals(List.of(orders.getLast()), single.world().snapshot().orders().queue(Side.RED));
        var both = Orders.apply(single, Go.INSTANCE);
        assertTrue(both.world().snapshot().orders().queue().isEmpty());
        Orders.unchanged(both, Go.INSTANCE);
    }

    @Test
    void mixedStackPaysIndividualForestCostsAndWaitsForItsSlowestMember() {
        var forest = new Cell(11, 10);
        var map = Orders.map().terrain(forest, Terrain.FOREST).build();
        var first = new WorldState(map, Orders.castles()).troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(Orders.TYPES.archer(), Side.RED, Orders.FIELD);
        var game = Orders.start(second.state());
        var moved = Orders.apply(game, Orders.to(forest, first.id(), second.id()));
        assertEquals(6, moved.world().unit(first.id()).orElseThrow().remainingMovement());
        assertEquals(9, moved.world().unit(second.id()).orElseThrow().remainingMovement());
        var target = new Cell(15, 10);
        var stopped = Orders.apply(moved, Orders.to(target, first.id(), second.id()));
        assertEquals(0, stopped.world().unit(first.id()).orElseThrow().remainingMovement());
        assertEquals(3, stopped.world().unit(second.id()).orElseThrow().remainingMovement());
        assertEquals(stopped.world().troops().location(first.id()), stopped.world().troops().location(second.id()));
        Orders.unchanged(stopped, Go.INSTANCE);
        var blue = Orders.apply(stopped, EndTurn.INSTANCE);
        var red = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        var arrived = Orders.apply(red, Go.INSTANCE);
        assertEquals(target, arrived.world().troops().location(first.id()).orElseThrow());
    }

    @Test
    void templeWinsAnEqualRouteAndThePartyContinuesAfterPickup() {
        var temple = new Cell(11, 10);
        var target = new Cell(12, 10);
        var map = Orders.map().place(new MapObject(MapObject.Type.TEMPLE, temple)).build();
        var world = new WorldState(map, Orders.castles());
        var red = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var donor = red.state().troops().add(Orders.TYPES.knight(), Side.RED, temple);
        var game = Orders.start(donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).removeUnit(donor.id()));
        var waiting = Orders.apply(game, Orders.to(target, red.id()));
        assertEquals(TurnPhase.PICKUP, waiting.turn().phase());
        assertEquals(temple, waiting.world().troops().location(red.id()).orElseThrow());
        assertEquals(7, waiting.world().unit(red.id()).orElseThrow().strength());
        var taken = Orders.apply(waiting, BonusCommand.Answer.TAKE_ALL);
        assertEquals(target, taken.world().troops().location(red.id()).orElseThrow());
        assertEquals(List.of(Bonus.FLIGHT), taken.world().unit(red.id()).orElseThrow().bonuses());
        var left = Orders.apply(waiting, BonusCommand.Answer.CLOSE);
        assertEquals(target, left.world().troops().location(red.id()).orElseThrow());
        assertTrue(left.world().bags().at(temple).isPresent());
    }

    @Test
    void guardsAFlightPassengerAndRejectsAnImpossibleStep() {
        var ridge = new Cell(11, 10);
        var map = Orders.map().terrain(ridge, Terrain.MOUNTAINS).build();
        var world = new WorldState(map, Orders.castles());
        var knight = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var griffin = knight.state().troops().add(Orders.TYPES.griffin(), Side.RED, Orders.FIELD);
        var game = Orders.start(griffin.state());
        Orders.reject(game, Side.RED, Orders.to(ridge, knight.id()), RejectionReason.INVALID_TARGET);
        var flying = Orders.apply(game, Orders.to(ridge, knight.id(), griffin.id()));
        Orders.reject(flying, Side.RED, new Dismiss(Set.of(griffin.id())), RejectionReason.UNSUPPORTED);
        Orders.reject(flying, Side.RED, Orders.to(Orders.FIELD, griffin.id()), RejectionReason.UNSUPPORTED);
        var gone = Orders.apply(flying, new Dismiss(Set.of(griffin.id(), knight.id())));
        assertTrue(gone.world().troops().stackAt(ridge).isEmpty());
    }
}
