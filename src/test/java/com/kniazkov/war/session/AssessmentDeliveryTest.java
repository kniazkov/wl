package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.CachedStrengthAssessment;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
final class AssessmentDeliveryTest {
    @TempDir
    private Path root;

    @Test
    void realRowsArriveBeforeResultAndAutosaveThenReopenWithExactHistory() throws Exception {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC(), new CachedStrengthAssessment());
            long number = games.create(assessment());
            var release = new CountDownLatch(1);
            try (var queue = games.open(number, SaveFailure::exit)) {
                var before = queue.current();
                var expected = SideStrengthPass.INSTANCE.analyze(new PositionGraph(before.forPlayer(Side.BLUE)));
                var saved = Files.readAllBytes(root.resolve("games/1.wl"));
                var entered = new CompletableFuture<AssessmentProgress>();
                var events = new ArrayList<AssessmentProgress>();
                var result = queue.advance(before, event -> {
                    events.add(event);
                    if (event.fighters() > 0 && entered.complete(event)) {
                        await(release);
                    }
                }).toCompletableFuture();
                assertTrue(entered.get(5, TimeUnit.SECONDS).fighters() > 0);
                assertFalse(result.isDone());
                assertSame(before, queue.current());
                assertArrayEquals(saved, Files.readAllBytes(root.resolve("games/1.wl")));
                release.countDown();
                assertSame(CommandResult.Applied.INSTANCE, result.get(5, TimeUnit.SECONDS));
                assertEquals(new AssessmentProgress(2, 2, 0, 0), events.getLast());
                assertEquals(expected, queue.current().forPlayer(Side.BLUE).strengthHistory().get(1));
                try (var reopened = games.open(number, SaveFailure::exit)) {
                    assertEquals(queue.current().game().snapshot(), reopened.current().game().snapshot());
                }
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void cancellationDuringRowsOrAfterLastModelNeverWrites() throws Exception {
        for (boolean all : List.of(false, true)) {
            var entered = new CompletableFuture<AssessmentProgress>();
            var release = new CountDownLatch(1);
            var written = new ArrayList<>();
            try (var queue = new CommandQueue(assessment(), written::add, SaveFailure::exit,
                    new CachedStrengthAssessment())) {
                var before = queue.current();
                var result = queue.advance(before, event -> {
                    if ((all ? event.models() == event.totalModels() : event.fighters() > 0)
                            && entered.complete(event)) {
                        await(release);
                    }
                }).toCompletableFuture();
                entered.get(5, TimeUnit.SECONDS);
                queue.cancelPreparation();
                release.countDown();
                assertThrows(ExecutionException.class, () -> result.get(5, TimeUnit.SECONDS));
                queue.awaitClosed();
                assertSame(before, queue.current());
                assertTrue(written.isEmpty());
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void cancelledAfterAssessmentDuringSaveConfirmsWithoutInterruptingTheWriter() throws Exception {
        var started = new CompletableFuture<Thread>();
        var release = new CountDownLatch(1);
        var interrupted = new AtomicBoolean();
        var events = new ArrayList<AssessmentProgress>();
        try (var queue = new CommandQueue(assessment(), snapshot -> {
            started.complete(Thread.currentThread());
            await(release);
            interrupted.set(Thread.currentThread().isInterrupted());
        }, SaveFailure::exit, new CachedStrengthAssessment())) {
            var before = queue.current();
            var result = queue.advance(before, events::add).toCompletableFuture();
            var worker = started.get(5, TimeUnit.SECONDS);
            assertEquals(new AssessmentProgress(2, 2, 0, 0), events.getLast());
            queue.cancelPreparation();
            assertSame(before, queue.current());
            release.countDown();
            assertSame(CommandResult.Applied.INSTANCE, result.get(5, TimeUnit.SECONDS));
            queue.awaitClosed();
            worker.join(1000);
            assertFalse(worker.isAlive());
            assertFalse(interrupted.get());
        } finally {
            release.countDown();
        }
    }

    @Test
    void alreadyCancelledAndOldLambdaDoNotInventProgress() {
        var events = new ArrayList<AssessmentProgress>();
        try (var queue = new CommandQueue(assessment(), snapshot -> { }, SaveFailure::exit)) {
            queue.cancelPreparation();
            assertThrows(RuntimeException.class,
                    () -> queue.advance(queue.current(), events::add).toCompletableFuture().join());
        }
        var session = new GameSession(assessment(), player -> Optional.empty());
        assertTrue(session.advance(session.current(), events::add).isEmpty());
        assertTrue(events.isEmpty());
    }

    @Test
    void lateCallbacksIgnoredAfterSuccessfulOrFailedAssessmentEvenOnSameThread() {
        for (boolean error : List.of(false, true)) {
            var assessment = new DelayedAssessment(error);
            var session = new GameSession(assessment(), assessment);
            var before = session.current();
            var events = new ArrayList<AssessmentProgress>();
            if (error) {
                assertThrows(IllegalStateException.class, () -> session.advance(before, events::add));
                assertTrue(session.pendingSave().isEmpty());
            } else {
                assertTrue(session.advance(before, events::add).isEmpty());
            }
            assessment.late();
            assertEquals(List.of(new AssessmentProgress(0, 2, 0, 0)), events);
            assertSame(before, session.current());
        }
    }

    private static GameState assessment() {
        var start = GameState.start(Orders.world().troops().add(Orders.TYPES.spearman(), Side.RED,
                Orders.FIELD).state(), Side.RED, 19);
        var result = start.settle(Side.RED).settle(Side.BLUE).refreshMovement();
        assertEquals(TurnPhase.ASSESSMENT, result.turn().phase());
        return result;
    }

    private static void await(CountDownLatch release) {
        try {
            if (!release.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Тест не освободил оценку");
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        }
    }

    private static final class DelayedAssessment implements StrengthAssessment {
        private final boolean error;
        private Consumer<AssessmentProgress> retained;

        DelayedAssessment(boolean error) {
            this.error = error;
        }

        @Override
        public Optional<RoundStrength> assess(PlayerPosition position) {
            return Optional.empty();
        }

        @Override
        public Optional<RoundStrength> assess(PlayerPosition position, Consumer<AssessmentProgress> progress) {
            retained = progress;
            progress.accept(new AssessmentProgress(0, 2, 0, 0));
            if (error) {
                throw new IllegalStateException("Сбой оценки");
            }
            return Optional.empty();
        }

        void late() {
            retained.accept(new AssessmentProgress(2, 2, 0, 0));
        }
    }
}
