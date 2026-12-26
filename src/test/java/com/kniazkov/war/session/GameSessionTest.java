package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.core.view.TurnView;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.SessionScenario.FIELD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Публикация позиции и представлений игроков при подтверждении автосохранения. */
final class GameSessionTest {
    private final GameState game = SessionScenario.orders(Side.RED);
    private final GameSession session = new GameSession(game);
    private final SessionPosition first = session.current();
    private final List<PositionKey> keys = Arrays.stream(Side.values()).map(first::key).toList();
    private final CancelOrder cancel = new CancelOrder(game.world().troops().ordersAt(FIELD).getFirst().members());
    private final CommandRequest request = new CommandRequest(first.key(Side.RED), cancel);

    @Test
    void providesOneStablePositionPerSideIncludingInactiveSides() {
        assertSame(game, first.game());
        assertEquals(0, first.revision());
        assertEquals(8, keys.size());
        for (var side : Side.values()) {
            var player = first.forPlayer(side);
            assertSame(player, session.current().forPlayer(side));
            assertSame(side, player.inspection().observer());
            assertTrue(player.pendingDecision().isEmpty());
            assertSame(game.world().map(), player.inspection().map());
            var key = player.key();
            assertEquals(new PositionKey(first.session(), 0, side), key);
            assertSame(key, session.current().key(side));
        }
        assertSame(first, first.next(game));
        assertThrows(NullPointerException.class, () -> first.forPlayer(null));
        assertThrows(NullPointerException.class, () -> first.key(null));
        assertThrows(NullPointerException.class, () -> new SessionPosition(null));
    }

    @Test
    void rejectsMissingOrMismatchedPlayerData() {
        var red = first.forPlayer(Side.RED);
        var blue = first.forPlayer(Side.BLUE);
        var empty = red.pendingDecision();
        var sites = red.sieges();
        var marches = red.marches();
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(null, red.inspection(), red.turn(), empty, sites, marches,
                        Map.of(), Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(red.key(), null, red.turn(), empty, sites, marches,
                        Map.of(), Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(red.key(), red.inspection(), red.turn(), null, sites, marches,
                        Map.of(), Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(red.key(), red.inspection(), null, empty, sites, marches,
                        Map.of(), Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(red.key(), red.inspection(), red.turn(), empty, null, marches,
                        Map.of(), Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PlayerPosition(red.key(), red.inspection(), red.turn(), empty, sites, null,
                        Map.of(), Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerPosition(red.key(), blue.inspection(), red.turn(), empty, sites, marches,
                        Map.of(), Map.of()));
    }

    @Test
    void rejectsNonPositiveRounds() {
        var red = first.forPlayer(Side.RED);
        for (int round : List.of(0, -1)) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PlayerPosition(red.key(), red.inspection(),
                            TurnView.of(TurnState.forSide(round, TurnPhase.ORDERS, Side.RED), red.key()),
                            Optional.empty(), red.sieges(), red.marches(), red.observations(), red.strengthHistory()));
        }
    }

    @Test
    void onlyTheOwnerCanInspectOrdersAndIndividualWarriors() {
        var red = first.forPlayer(Side.RED).inspection();
        var blue = first.forPlayer(Side.BLUE).inspection();
        var orders = red.ownOrders();
        assertEquals(2, orders.size());
        assertTrue(blue.ownOrders().isEmpty());
        assertTrue(blue.ownStack(FIELD).isEmpty());
        assertSame(Side.RED, blue.stack(FIELD).orElseThrow().owner());
        for (var order : orders) {
            for (var id : order.order().members()) {
                assertEquals(order.order(), red.ownUnit(id).orElseThrow().order().orElseThrow());
                assertTrue(blue.ownUnit(id).isEmpty());
            }
        }
    }

    @Test
    void publishesAllEightKeysOnlyAfterConfirmation() {
        assertTrue(session.prepare(Side.RED, request).isEmpty());
        var snapshot = session.pendingSave().orElseThrow();
        assertSame(first, session.current());
        assertEquals(2, first.game().world().troops().ordersAt(FIELD).size());
        assertEquals(1, snapshot.world().orders().queue(Side.RED).size());
        assertSame(CommandResult.Applied.INSTANCE, session.confirm(snapshot));
        var next = session.current();
        assertNotSame(first, next);
        assertSame(snapshot, next.game().snapshot());
        assertEquals(first.session(), next.session());
        assertEquals(1, next.revision());
        assertTrue(session.pendingSave().isEmpty());
        for (var old : keys) {
            assertSame(old, first.key(old.observer()));
            var player = next.forPlayer(old.observer());
            assertNotSame(first.forPlayer(old.observer()), player);
            var current = player.key();
            assertSame(current, next.key(old.observer()));
            assertNotSame(old, current);
            assertEquals(new PositionKey(old.session(), 1, old.observer()), current);
        }
        var remaining = next.forPlayer(Side.RED).inspection().ownOrders();
        var original = first.forPlayer(Side.RED).inspection().ownOrders();
        assertEquals(2, original.size());
        assertEquals(List.of(original.getLast()), remaining);
    }

    @Test
    void staleRequestAndFreshNoOpKeepEveryKeyAndSkipSaving() {
        session.prepare(Side.RED, request);
        session.confirm(session.pendingSave().orElseThrow());
        var current = session.current();
        var before = Arrays.stream(Side.values()).map(current::forPlayer).toList();
        assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                session.prepare(Side.RED, request).orElseThrow());
        assertSame(current, session.current());
        assertTrue(session.pendingSave().isEmpty());
        var fresh = new CommandRequest(current.key(Side.RED), cancel);
        assertSame(CommandResult.Unchanged.INSTANCE, session.prepare(Side.RED, fresh).orElseThrow());
        assertSame(current, session.current());
        assertTrue(session.pendingSave().isEmpty());
        before.forEach(player -> assertSame(player, session.current().forPlayer(player.key().observer())));
    }

    @Test
    void retriesSameSnapshotAndIgnoresEarlierConfirmation() {
        session.prepare(Side.RED, request);
        var saved = session.pendingSave().orElseThrow();
        assertThrows(IllegalStateException.class, () -> session.prepare(Side.RED, request));
        assertThrows(IllegalStateException.class, () -> session.confirm(game.snapshot()));
        assertSame(first, session.current());
        assertSame(saved, session.pendingSave().orElseThrow());
        session.confirm(saved);
        assertThrows(IllegalStateException.class, () -> session.confirm(saved));
        var current = session.current();
        var other = new CancelOrder(saved.world().orders().queue(Side.RED).getFirst().members());
        session.prepare(Side.RED, new CommandRequest(current.key(Side.RED), other));
        var pending = session.pendingSave().orElseThrow();
        assertThrows(IllegalStateException.class, () -> session.confirm(saved));
        assertSame(current, session.current());
        assertSame(pending, session.pendingSave().orElseThrow());
        session.confirm(pending);
        assertEquals(2, session.current().revision());
        assertTrue(session.current().game().world().troops().ordersAt(FIELD).isEmpty());
    }

    @Test
    void reloadingTheSameSnapshotStartsAnIndependentSession() {
        var restored = GameState.restore(game.world().map(), game.snapshot());
        var other = new GameSession(restored);
        assertNotEquals(first.session(), other.current().session());
        assertNotEquals(first.forPlayer(Side.RED).key(), other.current().forPlayer(Side.RED).key());
        assertEquals(first.revision(), other.current().revision());
        assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                other.prepare(Side.RED, request).orElseThrow());
        assertSame(restored, other.current().game());
        assertTrue(other.pendingSave().isEmpty());
    }

    @Test
    void changingPhaseAloneAdvancesThePosition() {
        var other = first.next(game.endTurn(Side.RED));
        assertSame(first.game().world(), other.game().world());
        assertEquals(first.session(), other.session());
        assertEquals(first.revision() + 1, other.revision());
        assertNotEquals(first.key(Side.RED), other.key(Side.RED));
        assertNotSame(first.forPlayer(Side.RED), other.forPlayer(Side.RED));
        assertEquals(first.forPlayer(Side.RED).inspection().ownOrders(),
                other.forPlayer(Side.RED).inspection().ownOrders());
    }
}
