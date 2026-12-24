package com.kniazkov.war.session;

import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Продолжение приказов после хода противника и смены состава. */
final class PursuitRouteTest {
    private static final Cell TARGET = new Cell(12, 10);

    @Test
    void shortOfPointsFollowsTheOriginalUnitEvenAfterItsStackSplits() {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, Orders.FIELD);
        var target = force.state().troops().add(Orders.TYPES.spearman(), Side.BLUE, TARGET);
        var other = target.state().troops().add(Orders.TYPES.archer(), Side.BLUE, TARGET);
        var game = Orders.start(other.state());
        var tired = game.world().withRemainingMovement(force.id(), 2);
        var current = game.pickups().afterEvent(Side.RED, tired, List.of());
        var waiting = Orders.apply(current, Orders.to(TARGET, force.id()));
        var order = waiting.world().snapshot().orders().orderOf(force.id()).orElseThrow();
        assertEquals(target.id(), order.goal().pursued().orElseThrow());
        assertFalse(order.goal().awaiting());
        var blue = Orders.apply(waiting, EndTurn.INSTANCE);
        var cell = new Cell(14, 10);
        var split = Orders.apply(blue, Side.BLUE, Orders.to(cell, target.id()));
        var resumed = Orders.apply(next(split), Go.INSTANCE);
        var chase = resumed.world().snapshot().orders().orderOf(force.id()).orElseThrow();
        assertEquals(cell, chase.destination());
        assertTrue(chase.goal().awaiting());
        assertEquals(game.snapshot().random().combat(), resumed.snapshot().random().combat());
        assertEquals(TARGET, resumed.world().troops().location(other.id()).orElseThrow());
        var dismissed = Orders.apply(blue, Side.BLUE, new Dismiss(Set.of(target.id())));
        var cancelled = Orders.apply(next(dismissed), Go.INSTANCE);
        assertTrue(cancelled.world().snapshot().orders().queue(Side.RED).isEmpty());
        assertEquals(TARGET, cancelled.world().troops().location(other.id()).orElseThrow());
    }

    @Test
    void endingTurnAtAnOfferedAttackNeverAuthorizesALaterAttack() {
        var force = Orders.world().troops().add(Orders.TYPES.dragon(), Side.RED, Orders.FIELD);
        var target = force.state().troops().add(Orders.TYPES.spearman(), Side.BLUE, TARGET);
        var game = Orders.start(target.state());
        var waiting = Orders.apply(game, Orders.to(TARGET, force.id()));
        var blue = Orders.apply(waiting, EndTurn.INSTANCE);
        var red = next(blue);
        Orders.unchanged(red, Go.INSTANCE);
        assertEquals(game.snapshot().random().combat(), red.snapshot().random().combat());
        assertTrue(red.world().unit(target.id()).isPresent());
    }

    @Test
    void anotherAcceptedMoveClearsConfirmationButARejectedOneDoesNot() {
        var force = Orders.world().troops().add(Orders.TYPES.dragon(), Side.RED, Orders.FIELD);
        var unit = force.state().troops().add(Orders.TYPES.archer(), Side.RED, Orders.HOME);
        var target = unit.state().troops().add(Orders.TYPES.spearman(), Side.BLUE, TARGET);
        var game = Orders.start(target.state());
        var waiting = Orders.apply(game, Orders.to(TARGET, force.id()));
        Orders.reject(waiting, Side.RED, Orders.to(new Cell(99, 99), unit.id()), RejectionReason.INVALID_TARGET);
        var attacked = Orders.apply(waiting, Go.INSTANCE);
        assertTrue(attacked.world().unit(target.id()).isEmpty());
        var moved = Orders.apply(waiting, Orders.to(new Cell(5, 5), unit.id()));
        var refocused = Orders.apply(moved, Go.INSTANCE);
        assertTrue(refocused.world().unit(target.id()).isPresent());
        assertEquals(game.snapshot().random(), refocused.snapshot().random());
    }

    @Test
    void twoMountedKnightsCannotMergeAboveMountains() {
        var ridge = new Cell(11, 10);
        var map = Orders.map().terrain(ridge, Terrain.MOUNTAINS).build();
        var world = new WorldState(map, Orders.castles());
        var first = world.troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var mount = first.state().troops().add(Orders.TYPES.griffin(), Side.RED, Orders.FIELD);
        var second = mount.state().troops().add(Orders.TYPES.knight(), Side.RED, TARGET);
        var extra = second.state().troops().add(Orders.TYPES.pegasus(), Side.RED, TARGET);
        var game = Orders.start(extra.state());
        var moved = Orders.apply(game, Orders.to(ridge, first.id(), mount.id()));
        Orders.reject(moved, Side.RED, Orders.to(ridge, second.id(), extra.id()), RejectionReason.INVALID_TARGET);
    }

    private static GameState next(GameState blue) {
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }
}
