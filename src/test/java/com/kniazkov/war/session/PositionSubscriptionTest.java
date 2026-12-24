package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Получение подтверждённых позиций одной стороны через подписку. */
@Timeout(10)
final class PositionSubscriptionTest {
    private final LinkedBlockingQueue<PlayerPosition> red = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<PlayerPosition> blue = new LinkedBlockingQueue<>();

    @Test
    void publishesOnlyChangesAndKeepsEachSidesView() throws Exception {
        try (var queue = open();
                var human = queue.positions(Side.RED).subscribe(Runnable::run, red::add);
                var ai = queue.positions(Side.BLUE).subscribe(Runnable::run, blue::add)) {
            var commands = queue.commands(Side.RED);
            var original = red.take();
            assertSame(queue.current().forPlayer(Side.RED), original);
            assertSame(queue.current().forPlayer(Side.BLUE), blue.take());
            var request = cancel(original);
            assertSame(CommandResult.Applied.INSTANCE, commands.submit(request).toCompletableFuture().get());
            var first = red.take();
            assertSame(queue.current().forPlayer(Side.RED), first);
            assertSame(queue.current().forPlayer(Side.BLUE), blue.take());
            assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                    commands.submit(request).toCompletableFuture().get());
            var repeat = new CommandRequest(first.key(), request.command());
            assertSame(CommandResult.Unchanged.INSTANCE, commands.submit(repeat).toCompletableFuture().get());
            assertSame(CommandResult.Applied.INSTANCE, commands.submit(cancel(first)).toCompletableFuture().get());
            assertSame(queue.current().forPlayer(Side.RED), red.take());
            var last = blue.take();
            assertSame(queue.current().forPlayer(Side.BLUE), last);
            assertEquals(2, last.key().revision());
            assertTrue(last.inspection().ownOrders().isEmpty());
        }
    }

    @Test
    void subscriptionDuringFailedSaveGetsPreviousPositionThenExactlyOneUpdate() throws Exception {
        var problem = new CompletableFuture<SaveFailure>();
        try (var queue = failFirstSave(problem)) {
            var original = queue.current().forPlayer(Side.RED);
            var commands = queue.commands(Side.RED);
            var result = commands.submit(cancel(original)).toCompletableFuture();
            var prompt = problem.get();
            try (var late = queue.positions(Side.RED).subscribe(Runnable::run, red::add)) {
                assertSame(original, red.take());
                assertFalse(result.isDone());
                assertTrue(prompt.retry());
                assertSame(CommandResult.Applied.INSTANCE, result.get());
                var first = red.take();
                assertSame(queue.current().forPlayer(Side.RED), first);
                assertSame(CommandResult.Applied.INSTANCE, commands.submit(cancel(first)).toCompletableFuture().get());
                assertEquals(2, red.take().key().revision());
            }
        }
    }

    @Test
    void subscribersSeeTheNewRightToIssueOrdersOnlyAfterRetrySucceeds() throws Exception {
        var problem = new CompletableFuture<SaveFailure>();
        try (var queue = failFirstSave(problem);
                var human = queue.positions(Side.RED).subscribe(Runnable::run, red::add);
                var ai = queue.positions(Side.BLUE).subscribe(Runnable::run, blue::add)) {
            var before = red.take();
            assertTrue(before.canIssueOrders());
            assertFalse(blue.take().canIssueOrders());
            var request = new CommandRequest(before.key(), EndTurn.INSTANCE);
            var answer = queue.commands(Side.RED).submit(request).toCompletableFuture();
            var prompt = problem.get();
            assertTrue(red.isEmpty());
            assertTrue(blue.isEmpty());
            assertSame(before, queue.current().forPlayer(Side.RED));
            assertTrue(prompt.retry());
            assertSame(CommandResult.Applied.INSTANCE, answer.get());
            var humanView = red.take();
            var aiView = blue.take();
            assertFalse(humanView.canIssueOrders());
            assertTrue(aiView.canIssueOrders());
            assertEquals(before.round(), aiView.round());
            assertEquals(humanView.round(), aiView.round());
            assertEquals(humanView.key().revision(), aiView.key().revision());
        }
    }

    @Test
    void slowInlineSubscriberCannotBlockCommandsOrAnotherSubscriber() throws Exception {
        var writer = new CompletableFuture<Thread>();
        var entered = new CompletableFuture<Thread>();
        var release = new CompletableFuture<Void>();
        try (var queue = new CommandQueue(SessionScenario.orders(Side.BLUE),
                snapshot -> writer.complete(Thread.currentThread()), error -> fail(error.cause()));
                var slow = queue.positions(Side.RED).subscribe(Runnable::run, position -> {
                    if (position.key().revision() == 1) {
                        entered.complete(Thread.currentThread());
                        release.orTimeout(5, TimeUnit.SECONDS).join();
                    }
                    red.add(position);
                });
                var fast = queue.positions(Side.BLUE).subscribe(Runnable::run, blue::add)) {
            var commands = queue.commands(Side.RED);
            assertEquals(0, blue.take().key().revision());
            var first = commands.submit(cancel(red.take())).toCompletableFuture();
            assertNotSame(writer.get(), entered.get());
            assertSame(CommandResult.Applied.INSTANCE, first.get());
            assertEquals(1, blue.take().key().revision());
            var next = cancel(queue.current().forPlayer(Side.RED));
            assertSame(CommandResult.Applied.INSTANCE, commands.submit(next).toCompletableFuture().get());
            assertEquals(2, blue.take().key().revision());
            assertTrue(red.isEmpty());
            release.complete(null);
            assertEquals(1, red.take().key().revision());
            assertEquals(2, red.take().key().revision());
        } finally {
            release.complete(null);
        }
    }

    @Test
    void poolReceivesTheNextTaskOnlyAfterTheCallbackThatIssuedACommandReturns() throws Exception {
        var submissions = new AtomicInteger();
        var counts = new LinkedBlockingQueue<Integer>();
        var results = new LinkedBlockingQueue<CommandResult>();
        try (var queue = open(); var pool = Executors.newFixedThreadPool(3)) {
            Executor executor = task -> {
                submissions.incrementAndGet();
                pool.execute(task);
            };
            var commands = queue.commands(Side.RED);
            try (var subscription = queue.positions(Side.RED).subscribe(executor, position -> {
                if (!position.inspection().ownOrders().isEmpty()) {
                    var result = commands.submit(cancel(position)).toCompletableFuture();
                    results.add(result.orTimeout(5, TimeUnit.SECONDS).join());
                }
                counts.add(submissions.get());
                red.add(position);
            })) {
                for (int revision = 0; revision <= 2; revision++) {
                    assertEquals(revision, red.take().key().revision());
                    assertEquals(revision + 1, counts.take());
                }
                assertSame(CommandResult.Applied.INSTANCE, results.take());
                assertSame(CommandResult.Applied.INSTANCE, results.take());
            }
        }
    }

    @Test
    void lateSubscriberStartsAtCurrentRevisionAndCanCloseBeforeFirstCall() throws Exception {
        var tasks = new LinkedBlockingQueue<Runnable>();
        var cancelled = new LinkedBlockingQueue<PlayerPosition>();
        try (var queue = open()) {
            applyNext(queue);
            var positions = queue.positions(Side.RED);
            try (var active = positions.subscribe(Runnable::run, red::add);
                    var detached = positions.subscribe(tasks::add, cancelled::add)) {
                assertEquals(1, red.take().key().revision());
                var scheduled = tasks.take();
                applyNext(queue);
                detached.close();
                scheduled.run();
                assertTrue(cancelled.isEmpty());
                assertEquals(2, red.take().key().revision());
            }
        }
    }

    @Test
    void closingQueueDiscardsScheduledUpdatesAndPreventsNewSubscriptions() throws Exception {
        var tasks = new LinkedBlockingQueue<Runnable>();
        try (var queue = open()) {
            var positions = queue.positions(Side.RED);
            try (var subscription = positions.subscribe(tasks::add, red::add)) {
                var scheduled = tasks.take();
                applyNext(queue);
                queue.close();
                scheduled.run();
                assertTrue(red.isEmpty());
                assertThrows(IllegalStateException.class, () -> positions.subscribe(tasks::add, red::add));
            }
        }
    }

    @Test
    void validatesSubscriptionArguments() {
        try (var queue = open()) {
            assertThrows(NullPointerException.class, () -> queue.positions(null));
            var positions = queue.positions(Side.RED);
            assertThrows(NullPointerException.class, () -> positions.subscribe(null, red::add));
            assertThrows(NullPointerException.class, () -> positions.subscribe(Runnable::run, null));
        }
    }

    private static CommandQueue failFirstSave(CompletableFuture<SaveFailure> problem) {
        var attempts = new AtomicInteger();
        return new CommandQueue(SessionScenario.orders(Side.RED), snapshot -> {
            if (attempts.incrementAndGet() == 1) {
                throw new IOException("Недостаточно места");
            }
        }, problem::complete);
    }

    private static CommandQueue open() {
        return new CommandQueue(SessionScenario.orders(Side.RED), snapshot -> { }, error -> fail(error.cause()));
    }

    private static void applyNext(CommandQueue queue) throws Exception {
        var request = cancel(queue.current().forPlayer(Side.RED));
        var result = queue.commands(Side.RED).submit(request).toCompletableFuture();
        assertSame(CommandResult.Applied.INSTANCE, result.get());
    }

    private static CommandRequest cancel(PlayerPosition position) {
        var order = position.inspection().ownOrders().getFirst().order();
        return new CommandRequest(position.key(), new CancelOrder(order.members()));
    }
}
