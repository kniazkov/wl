package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.subscription.PositionSource;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.ui.input.PlayerInput;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимый порядок ответов сеанса и обновлений экрана в потоке интерфейса. */
@Timeout(10)
final class PlayerInputTest {
    private final SessionPosition start = new SessionPosition(SessionScenario.orders(Side.RED));
    private final SessionPosition next = start.next(start.game().endTurn(Side.RED));
    private final PlayerPosition initial = start.forPlayer(Side.RED);
    private final CommandRequest first = cancel(initial, 0);
    private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    private final List<CommandRequest> sent = new ArrayList<>();
    private final List<PlayerPosition> shown = new ArrayList<>();
    private final TestControls controls = new TestControls();
    private final PlayerInput input = new PlayerInput(this::send, tasks::add, controls);
    private CompletableFuture<CommandResult> reply;
    private Consumer<PlayerPosition> publish;
    private boolean detached;

    @BeforeEach
    void connect() {
        PositionSource source = (executor, listener) -> {
            publish = position -> executor.execute(() -> listener.accept(position));
            publish.accept(initial);
            return () -> detached = true;
        };
        input.connect(source, position -> {
            if (reply != null) {
                assertTrue(controls.blocked());
            }
            shown.add(position);
        });
        tasks.remove().run();
    }

    @AfterEach
    void close() {
        input.close();
        assertTrue(detached);
    }

    @Test
    void responseFirstWaitsForDisplayFromTheSameSessionAndSide() {
        var result = input.submit(first);
        assertTrue(controls.blocked());
        reply.complete(CommandResult.Applied.INSTANCE);
        tasks.remove().run();
        assertSame(CommandResult.Applied.INSTANCE, result.toCompletableFuture().join());
        assertTrue(controls.blocked());
        display(initial);
        display(next.forPlayer(Side.BLUE));
        display(new SessionPosition(start.game()).next(next.game()).forPlayer(Side.RED));
        assertTrue(controls.blocked());
        assertCancelled(input.submit(cancel(initial, 1)));
        display(next.forPlayer(Side.RED));
        assertFalse(controls.blocked());
        assertEquals(1, controls.releases());
        assertEquals(List.of(first), sent);
    }

    @Test
    void displayFirstWaitsForResponseAndKeepsInspectionAvailable() {
        input.submit(first);
        assertCancelled(input.submit(first));
        display(next.forPlayer(Side.RED));
        assertSame(next.forPlayer(Side.RED), shown.getLast());
        assertTrue(shown.getLast().inspection().ownStack(SessionScenario.FIELD).isPresent());
        assertTrue(controls.blocked());
        var second = cancel(shown.getLast(), 1);
        assertCancelled(input.submit(second));
        reply.complete(CommandResult.Applied.INSTANCE);
        assertTrue(controls.blocked());
        tasks.remove().run();
        assertFalse(controls.blocked());
        assertEquals(List.of(first), sent);
        input.submit(second);
        assertEquals(List.of(first, second), sent);
        assertTrue(controls.rejections().isEmpty());
    }

    @Test
    void unchangedNeedsNoPositionAndDoesNotCarryAnEarlierUpdateIntoTheNextRequest() {
        input.submit(first);
        display(next.forPlayer(Side.RED));
        reply.complete(CommandResult.Unchanged.INSTANCE);
        tasks.remove().run();
        assertFalse(controls.blocked());
        input.submit(cancel(shown.getLast(), 1));
        reply.complete(CommandResult.Applied.INSTANCE);
        tasks.remove().run();
        assertTrue(controls.blocked());
        display(next.next(start.game()).forPlayer(Side.RED));
        assertFalse(controls.blocked());
        assertEquals(2, controls.releases());
    }

    @Test
    void everyRejectionReportsItsReasonOnceAndRestoresInputWithoutAnUpdate() {
        for (var reason : RejectionReason.values()) {
            var result = input.submit(first);
            var rejection = new CommandResult.Rejected(reason);
            reply.complete(rejection);
            assertTrue(controls.blocked());
            tasks.remove().run();
            assertSame(rejection, result.toCompletableFuture().join());
            assertFalse(controls.blocked());
        }
        assertEquals(List.of(RejectionReason.values()), controls.rejections());
        assertEquals(sent.size(), controls.releases());
        assertEquals(List.of(initial), shown);
    }

    @Test
    void abandoningTheReplyDoesNotCancelTheUiTransition() {
        var result = input.submit(first);
        assertTrue(result.toCompletableFuture().cancel(false));
        assertCancelled(input.submit(first));
        reply.complete(CommandResult.Unchanged.INSTANCE);
        tasks.remove().run();
        assertFalse(controls.blocked());
        assertEquals(List.of(first), sent);
    }

    @Test
    void failuresRestoreInputWithoutInventingARejection() {
        var error = new IOException("Сеанс прерван");
        var result = input.submit(first).toCompletableFuture();
        reply.completeExceptionally(error);
        tasks.remove().run();
        assertSame(error, assertThrows(CompletionException.class, result::join).getCause());
        assertFalse(controls.blocked());
        assertTrue(controls.rejections().isEmpty());
    }

    @Test
    void synchronousFailureDoesNotLeaveTheScreenBlocked() {
        var error = new IllegalStateException("Отправка недоступна");
        try (var broken = new PlayerInput(request -> {
            throw error;
        }, tasks::add, controls)) {
            assertCancelled(broken.submit(first));
            broken.connect((executor, listener) -> () -> { }, shown::add);
            assertSame(error, assertThrows(IllegalStateException.class, () -> broken.submit(first)));
            assertFalse(controls.blocked());
            assertTrue(controls.rejections().isEmpty());
        }
    }

    @Test
    void closingScreenDiscardsLateCallbacksAndClicks() {
        input.submit(first);
        reply.complete(new CommandResult.Rejected(RejectionReason.STALE_POSITION));
        publish.accept(next.forPlayer(Side.RED));
        input.close();
        tasks.remove().run();
        tasks.remove().run();
        assertCancelled(input.submit(first));
        assertEquals(0, controls.releases());
        assertTrue(controls.rejections().isEmpty());
        assertEquals(List.of(initial), shown);
        assertEquals(List.of(first), sent);
    }

    private CompletionStage<CommandResult> send(CommandRequest request) {
        assertTrue(controls.blocked());
        sent.add(request);
        reply = new CompletableFuture<>();
        return reply;
    }

    private void display(PlayerPosition position) {
        publish.accept(position);
        tasks.remove().run();
    }

    private static CommandRequest cancel(PlayerPosition position, int index) {
        var members = position.inspection().ownOrders().get(index).order().members();
        return new CommandRequest(position.key(), new CancelOrder(members));
    }

    private static void assertCancelled(CompletionStage<CommandResult> result) {
        var failure = result.handle((value, error) -> error).toCompletableFuture();
        assertTrue(failure.isDone());
        assertInstanceOf(CancellationException.class, failure.join());
    }
}
