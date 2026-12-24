package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Общая очередь человека и ИИ, граница подтверждения и остановка сеанса. */
@Timeout(10)
final class CommandQueueTest {
    private final GameState game = SessionScenario.orders(Side.RED);
    private final CommandResult stale = new CommandResult.Rejected(RejectionReason.STALE_POSITION);

    @Test
    void waitsForSaveAndChecksBothSendersAtExecution() throws Exception {
        var started = new CompletableFuture<Thread>();
        var release = new CompletableFuture<Void>();
        var writes = new AtomicInteger();
        try (var queue = new CommandQueue(game, snapshot -> {
            writes.incrementAndGet();
            started.complete(Thread.currentThread());
            release.orTimeout(5, TimeUnit.SECONDS).join();
        }, failure -> fail(failure.cause()))) {
            var first = queue.current();
            var view = first.forPlayer(Side.RED);
            var red = queue.commands(Side.RED);
            var request = cancel(queue);
            var result = red.submit(request).toCompletableFuture();
            assertNotSame(Thread.currentThread(), started.get());
            var duplicate = red.submit(request).toCompletableFuture();
            var blue = new CommandRequest(first.key(Side.BLUE), request.command());
            var other = queue.commands(Side.BLUE).submit(blue).toCompletableFuture();
            assertSame(first, queue.current());
            assertSame(view, queue.current().forPlayer(Side.RED));
            assertEquals(2, view.inspection().ownOrders().size());
            assertFalse(result.isDone());
            assertFalse(duplicate.isDone());
            assertFalse(other.isDone());
            release.complete(null);
            assertSame(CommandResult.Applied.INSTANCE, result.get());
            var current = queue.current().forPlayer(Side.RED);
            assertEquals(1, current.key().revision());
            assertEquals(1, current.inspection().ownOrders().size());
            assertEquals(2, view.inspection().ownOrders().size());
            assertEquals(stale, duplicate.get());
            assertEquals(stale, other.get());
            assertEquals(1, writes.get());
        } finally {
            release.complete(null);
        }
    }

    @Test
    void bindsTheSenderAndSkipsSavingRejectedAndUnchangedRequests() throws Exception {
        var writes = new AtomicInteger();
        try (var queue = new CommandQueue(game, saved -> writes.incrementAndGet(), error -> fail(error.cause()))) {
            var red = queue.commands(Side.RED);
            var blue = queue.commands(Side.BLUE);
            var first = queue.current();
            var request = cancel(queue);
            assertEquals(stale, blue.submit(request).toCompletableFuture().get());
            var ownKey = new CommandRequest(first.key(Side.BLUE), request.command());
            assertEquals(new CommandResult.Rejected(RejectionReason.WRONG_SIDE),
                    blue.submit(ownKey).toCompletableFuture().get());
            assertSame(first, queue.current());
            assertEquals(0, writes.get());
            assertSame(CommandResult.Applied.INSTANCE, red.submit(request).toCompletableFuture().get());
            var current = queue.current();
            var fresh = new CommandRequest(current.key(Side.RED), request.command());
            assertSame(CommandResult.Unchanged.INSTANCE, red.submit(fresh).toCompletableFuture().get());
            assertSame(current, queue.current());
            assertEquals(1, writes.get());
        }
    }

    @Test
    void usesOneWorkerForSuccessiveAiCommands() throws Exception {
        var threads = new ArrayList<Thread>();
        var ai = SessionScenario.orders(Side.BLUE);
        try (var queue = new CommandQueue(ai, saved -> threads.add(Thread.currentThread()),
                error -> fail(error.cause()))) {
            var red = queue.commands(Side.RED);
            assertSame(CommandResult.Applied.INSTANCE, red.submit(cancel(queue)).toCompletableFuture().get());
            assertSame(CommandResult.Applied.INSTANCE, red.submit(cancel(queue)).toCompletableFuture().get());
            assertEquals(2, queue.current().revision());
            assertEquals(2, threads.size());
            assertNotSame(Thread.currentThread(), threads.getFirst());
            assertSame(threads.getFirst(), threads.getLast());
        }
    }

    @Test
    void retryAfterTwoFailuresUsesTheSameSnapshotAndAcceptsEachDecisionOnce() throws Exception {
        var failures = new LinkedBlockingQueue<SaveFailure>();
        var attempts = new ArrayList<GameSnapshot>();
        var problem = new IOException("Нет места");
        try (var queue = new CommandQueue(game, snapshot -> {
            attempts.add(snapshot);
            if (attempts.size() < 3) {
                throw problem;
            }
        }, failures::add)) {
            var initial = queue.current();
            var commands = queue.commands(Side.RED);
            var request = cancel(queue);
            var result = commands.submit(request).toCompletableFuture();
            var first = failures.take();
            assertSame(problem, first.cause());
            var next = commands.submit(request).toCompletableFuture();
            assertTrue(first.retry());
            var second = failures.take();
            assertFalse(first.exit());
            assertSame(initial, queue.current());
            assertFalse(result.isDone());
            assertFalse(next.isDone());
            assertTrue(second.retry());
            assertSame(CommandResult.Applied.INSTANCE, result.get());
            assertEquals(stale, next.get());
            assertEquals(3, attempts.size());
            assertEquals(1, queue.current().revision());
            attempts.forEach(snapshot -> assertSame(queue.current().game().snapshot(), snapshot));
        }
    }

    @Test
    void exitKeepsTheLastConfirmedPositionAndFailsEveryPendingRequest() throws Exception {
        var prompt = new CompletableFuture<SaveFailure>();
        var problem = new IOException("Ошибка записи");
        try (var queue = new CommandQueue(game, snapshot -> {
            throw problem;
        }, prompt::complete)) {
            var first = queue.current();
            var red = queue.commands(Side.RED);
            var result = red.submit(cancel(queue)).toCompletableFuture();
            var failure = prompt.get();
            var next = red.submit(cancel(queue)).toCompletableFuture();
            assertTrue(failure.exit());
            assertFalse(failure.retry());
            assertSame(problem, assertThrows(ExecutionException.class, result::get).getCause());
            assertSame(first, queue.current());
            assertClosed(next);
            assertClosed(red.submit(cancel(queue)).toCompletableFuture());
        }
    }

    @Test
    void closingReleasesTheWorkerWithoutWaitingForAChoice() throws Exception {
        var prompt = new CompletableFuture<SaveFailure>();
        var problem = new IOException("Ошибка записи");
        CompletableFuture<CommandResult> result;
        try (var queue = new CommandQueue(game, snapshot -> {
            throw problem;
        }, prompt::complete)) {
            result = queue.commands(Side.RED).submit(cancel(queue)).toCompletableFuture();
            prompt.get();
        }
        assertSame(problem, assertThrows(ExecutionException.class, result::get).getCause());
        assertFalse(prompt.get().retry());
    }

    @Test
    void anotherSessionRunsWhileTheFirstWaitsAndCancellationOnlyAffectsTheCaller() throws Exception {
        var prompt = new CompletableFuture<SaveFailure>();
        var writes = new AtomicInteger();
        var otherWrites = new ArrayList<GameSnapshot>();
        try (var queue = new CommandQueue(game, snapshot -> {
            if (writes.incrementAndGet() == 1) {
                throw new IOException("Ошибка записи");
            }
        }, prompt::complete);
                var other = new CommandQueue(game, otherWrites::add, failure -> fail(failure.cause()))) {
            var result = queue.commands(Side.RED).submit(cancel(queue));
            var failure = prompt.get();
            assertTrue(result.toCompletableFuture().cancel(false));
            var independent = other.commands(Side.RED).submit(cancel(other));
            assertSame(CommandResult.Applied.INSTANCE, independent.toCompletableFuture().get());
            assertEquals(List.of(other.current().game().snapshot()), otherWrites);
            assertEquals(0, queue.current().revision());
            assertTrue(failure.retry());
            assertSame(CommandResult.Applied.INSTANCE, result.toCompletableFuture().get());
            assertEquals(1, queue.current().revision());
        }
    }

    private static CommandRequest cancel(CommandQueue queue) {
        var position = queue.current().forPlayer(Side.RED);
        var order = position.inspection().ownOrders().getFirst().order();
        return new CommandRequest(position.key(), new CancelOrder(order.members()));
    }

    private static void assertClosed(CompletableFuture<CommandResult> result) {
        var failure = assertThrows(ExecutionException.class, result::get);
        assertInstanceOf(RejectedExecutionException.class, failure.getCause());
    }
}
