package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static com.kniazkov.war.session.SessionScenario.FIELD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Передача хода через сеанс, включая сохранение на границе раундов. */
@Timeout(10)
final class EndTurnTest {
    @Test
    void handsOverAfterSavingEvenWhenUnitsStillHaveMovementAndOrders() {
        for (var human : List.of(Side.RED, Side.BLUE)) {
            var game = SessionScenario.orders(human);
            var session = new GameSession(game);
            var before = session.current();
            var orders = game.world().troops().ordersAt(FIELD);
            assertEquals(2, orders.size());
            var id = orders.getFirst().members().iterator().next();
            assertTrue(game.world().unit(id).orElseThrow().remainingMovement() > 0);

            assertTrue(session.prepare(Side.RED, end(before, Side.RED)).isEmpty());
            var saved = session.pendingSave().orElseThrow();
            assertSame(before, session.current());
            assertViews(session.current(), 1, Set.of(Side.RED));
            assertEquals(TurnState.forSide(1, TurnPhase.ORDERS, Side.BLUE), saved.turn());
            assertSame(CommandResult.Applied.INSTANCE, session.confirm(saved));
            var after = session.current();
            assertViews(after, 1, Set.of(Side.BLUE));
            assertViews(before, 1, Set.of(Side.RED));
            assertEquals(before.revision() + 1, after.revision());
            assertSame(game.world(), after.game().world());
            assertSame(game.snapshot().random(), saved.random());
            var restored = GameState.restore(game.world().map(), saved);
            assertEquals(saved.turn(), restored.turn());
            assertViews(new SessionPosition(restored), 1, Set.of(Side.BLUE));
            assertEquals(orders, restored.world().troops().ordersAt(FIELD));
        }
    }

    @Test
    void lastPlayerLeavesProductionForOneSeparateStepAfterReload() {
        var game = SessionScenario.orders(Side.BLUE);
        var home = game.world().snapshot().deployment().castlesInCaptureOrder(Side.RED).getFirst();
        var ordered = game.orderProduction(Side.RED, home, game.world().rules().units().spearman());
        var session = new GameSession(ordered);
        finish(session, Side.RED);
        finish(session, Side.BLUE);
        var last = session.current().game();
        assertEquals(TurnState.global(1, TurnPhase.PRODUCTION), last.turn());
        assertViews(session.current(), 1, Set.of());
        assertSame(ordered.world(), last.world());
        assertTrue(last.world().troops().stackAt(home).isEmpty());
        assertRejected(session, Side.BLUE, RejectionReason.WRONG_PHASE);

        var restored = GameState.restore(last.world().map(), last.snapshot());
        var next = restored.finishProduction();
        assertEquals(TurnState.forSide(2, TurnPhase.PAYROLL, Side.RED), next.turn());
        assertViews(new SessionPosition(next), 2, Set.of());
        assertEquals(1, next.world().troops().stackAt(home).orElseThrow().members().size());
        var red = next.settle(Side.RED).settle(Side.BLUE).refreshMovement().finishAssessment(Side.RED);
        assertEquals(TurnState.forSide(2, TurnPhase.ORDERS, Side.RED), red.turn());
        assertViews(new SessionPosition(red), 2, Set.of(Side.RED));
        assertEquals(game.world().troops().ordersAt(FIELD), red.world().troops().ordersAt(FIELD));
    }

    @Test
    void rejectsAnotherSideAndCommandsOutsideOrdersWithoutSaving() {
        var game = SessionScenario.orders(Side.RED);
        var session = new GameSession(game);
        assertRejected(session, Side.BLUE, RejectionReason.WRONG_SIDE);
        assertRejected(session, Side.BLACK, RejectionReason.WRONG_SIDE);
        var payroll = new GameSession(GameState.start(game.world(), Side.RED, 17));
        assertRejected(payroll, Side.RED, RejectionReason.WRONG_PHASE);
        assertRejected(payroll, Side.BLUE, RejectionReason.WRONG_PHASE);
    }

    @Test
    void nextPlayerMustResolveDeferredPickupBeforeEndingTurn() {
        var game = SessionScenario.orders(Side.BLUE);
        var site = new Cell(20, 20);
        var knight = game.world().troops().add(game.world().rules().units().knight(), Side.BLUE, site);
        var world = knight.state().withBonuses(knight.id(), List.of(Bonus.COMMAND_2))
                .bags().drop(Side.BLUE, knight.id(), Set.of(0));
        var session = new GameSession(game.pickups().afterEvent(Side.RED, world, List.of(site)));
        assertTrue(session.current().forPlayer(Side.BLUE).pendingDecision().isEmpty());
        finish(session, Side.RED);
        var blue = session.current().game();
        assertEquals(TurnState.forSide(1, TurnPhase.PICKUP, Side.BLUE), blue.turn());
        for (var side : Side.values()) {
            assertEquals(blue.pickups().view(side), session.current().forPlayer(side).pendingDecision());
        }
        assertViews(session.current(), 1, Set.of());
        assertRejected(session, Side.BLUE, RejectionReason.WRONG_PHASE);
        var restored = GameState.restore(world.map(), blue.snapshot());
        assertTrue(restored.pickups().view(Side.BLUE).isPresent());
        var resumed = new GameSession(restored.pickups().close(Side.BLUE, site));
        assertTrue(resumed.current().forPlayer(Side.BLUE).pendingDecision().isEmpty());
        assertViews(resumed.current(), 1, Set.of(Side.BLUE));
        finish(resumed, Side.BLUE);
        assertEquals(TurnState.global(1, TurnPhase.PRODUCTION), resumed.current().game().turn());
    }

    @Test
    void queuedRequestsFromPreviousPositionCannotSkipTheNextPlayersTurn() throws Exception {
        var saves = new ArrayList<GameSnapshot>();
        var game = SessionScenario.orders(Side.RED);
        try (var queue = new CommandQueue(game, saves::add, error -> fail(error.cause()))) {
            var first = queue.current();
            var red = queue.commands(Side.RED);
            var blue = queue.commands(Side.BLUE);
            var request = end(first, Side.RED);
            var sent = red.submit(request);
            var repeat = red.submit(request);
            var early = blue.submit(end(first, Side.BLUE));
            assertSame(CommandResult.Applied.INSTANCE, sent.toCompletableFuture().get());
            var stale = new CommandResult.Rejected(RejectionReason.STALE_POSITION);
            assertEquals(stale, repeat.toCompletableFuture().get());
            assertEquals(stale, early.toCompletableFuture().get());
            var current = queue.current();
            assertEquals(TurnState.forSide(1, TurnPhase.ORDERS, Side.BLUE), current.game().turn());
            assertEquals(List.of(current.game().snapshot()), saves);
            assertSame(CommandResult.Applied.INSTANCE,
                    blue.submit(end(current, Side.BLUE)).toCompletableFuture().get());
            assertEquals(2, saves.size());
            assertEquals(TurnState.global(1, TurnPhase.PRODUCTION), saves.getLast().turn());
        }
    }

    private static void assertViews(SessionPosition position, int round, Set<Side> allowed) {
        for (var side : Side.values()) {
            var player = position.forPlayer(side);
            assertEquals(round, player.round());
            assertEquals(allowed.contains(side), player.canIssueOrders(), side.name());
        }
    }

    private static CommandRequest end(SessionPosition position, Side sender) {
        return new CommandRequest(position.key(sender), EndTurn.INSTANCE);
    }

    private static void finish(GameSession session, Side sender) {
        assertTrue(session.prepare(sender, end(session.current(), sender)).isEmpty());
        assertSame(CommandResult.Applied.INSTANCE, session.confirm(session.pendingSave().orElseThrow()));
    }

    private static void assertRejected(GameSession session, Side sender, RejectionReason reason) {
        var current = session.current();
        var result = session.prepare(sender, end(current, sender)).orElseThrow();
        assertEquals(new CommandResult.Rejected(reason), result);
        assertSame(current, session.current());
        assertTrue(session.pendingSave().isEmpty());
    }
}
