package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Отмена вычисления не прерывает начатую запись и прекращает ожидание решения при сбое записи. */
@Timeout(10)
final class PreparationCancellationTest {
    @Test
    void cancellationWhileSavingConfirmsSnapshotWithoutInterruptingWriter() throws Exception {
        var started = new CompletableFuture<Thread>();
        var release = new CompletableFuture<Void>();
        var interrupted = new AtomicBoolean();
        try (var queue = new CommandQueue(SessionScenario.orders(Side.RED), snapshot -> {
            started.complete(Thread.currentThread());
            release.join();
            interrupted.set(Thread.currentThread().isInterrupted());
        }, failure -> fail(failure.cause()))) {
            var old = queue.current();
            var result = command(queue);
            var worker = started.get(5, TimeUnit.SECONDS);
            queue.cancelPreparation();
            assertSame(old, queue.current());
            assertFalse(result.isDone());
            release.complete(null);
            assertSame(CommandResult.Applied.INSTANCE, result.get());
            queue.awaitClosed();
            worker.join(1000);
            assertFalse(worker.isAlive());
            assertFalse(interrupted.get());
            assertTrue(queue.current().revision() > old.revision());
        } finally {
            release.complete(null);
        }
    }

    @Test
    void cancellationDuringFailedSaveReleasesQueueAndKeepsConfirmedPosition() throws Exception {
        var prompt = new CompletableFuture<SaveFailure>();
        var error = new IOException("Ошибка записи");
        try (var queue = new CommandQueue(SessionScenario.orders(Side.RED), snapshot -> {
            throw error;
        }, prompt::complete)) {
            var old = queue.current();
            var result = command(queue);
            var failure = prompt.get(5, TimeUnit.SECONDS);
            queue.cancelPreparation();
            queue.awaitClosed();
            assertSame(error, assertThrows(ExecutionException.class, result::get).getCause());
            assertSame(old, queue.current());
            assertFalse(failure.retry());
        }
    }

    private static CompletableFuture<CommandResult> command(CommandQueue queue) {
        var position = queue.current().forPlayer(Side.RED);
        var order = position.inspection().ownOrders().getFirst().order();
        return queue.commands(Side.RED).submit(new CommandRequest(position.key(), new CancelOrder(order.members())))
                .toCompletableFuture();
    }
}
