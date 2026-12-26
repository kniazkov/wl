package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(15)
final class AlternativePoolTest {
    private static final List<Cell> TARGETS = List.of(new Cell(0, 0), new Cell(1, 0), new Cell(2, 0));
    private static final long MIB = 1024L * 1024;

    @Test
    void capacityReservesMemoryAndProcessorAndSmallMapsStaySequential() {
        assertEquals(1, AlternativePool.capacity(64, 16, 4096 * MIB));
        assertEquals(1, AlternativePool.capacity(256, 2, 4096 * MIB));
        assertEquals(1, AlternativePool.capacity(256, 8, 512 * MIB));
        assertEquals(2, AlternativePool.capacity(256, 8, 768 * MIB));
        assertEquals(3, AlternativePool.capacity(256, 8, 1536 * MIB));
    }

    @Test
    void boundedSlidingWindowReturnsByInputIndexEvenWhenThirdCompletesBeforeFirst() {
        var third = new CountDownLatch(1);
        var first = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        try (var pool = new AlternativePool(2)) {
            var actual = pool.calculate(TARGETS, target -> {
                peak.accumulateAndGet(active.incrementAndGet(), Math::max);
                try {
                    if (target.x() == 0) {
                        first.countDown();
                        await(third);
                    } else if (target.x() == 1) {
                        await(first);
                    } else if (target.x() == 2) {
                        third.countDown();
                    }
                    return OptionalInt.of(target.x());
                } finally {
                    active.decrementAndGet();
                }
            });
            assertEquals(List.of(OptionalInt.of(0), OptionalInt.of(1), OptionalInt.of(2)), actual);
            assertEquals(2, peak.get());
            assertEquals(0, active.get());
        }
    }

    @Test
    void ownerCancellationWaitsForAllWorkersAndPreservesInterrupt() throws Exception {
        var blocking = new BlockingTargets();
        var finished = new CompletableFuture<Boolean>();
        var owner = Thread.ofPlatform().start(() -> {
            try (var pool = new AlternativePool(2)) {
                assertThrows(CancellationException.class, () -> pool.calculate(TARGETS, blocking));
                finished.complete(Thread.currentThread().isInterrupted());
            } catch (RuntimeException | AssertionError failure) {
                finished.completeExceptionally(failure);
            }
        });
        try {
            await(blocking.entered);
            owner.interrupt();
            await(blocking.stopping);
            assertEquals(2, blocking.active.get());
            assertFalse(finished.isDone());
            blocking.release.countDown();
            assertTrue(finished.get(5, TimeUnit.SECONDS));
            owner.join(5000);
            assertFalse(owner.isAlive());
            assertEquals(0, blocking.active.get());
        } finally {
            blocking.release.countDown();
            owner.interrupt();
        }
    }

    @Test
    void failedTargetStopsItsPeerBeforePropagatingOriginalException() {
        var entered = new CountDownLatch(1);
        var active = new AtomicInteger();
        var problem = new IllegalStateException("Сбой альтернативы");
        try (var pool = new AlternativePool(2)) {
            var failure = assertThrows(IllegalStateException.class, () -> pool.calculate(TARGETS, target -> {
                if (target.x() == 0) {
                    await(entered);
                    throw problem;
                }
                active.incrementAndGet();
                entered.countDown();
                try {
                    new CountDownLatch(1).await();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } finally {
                    active.decrementAndGet();
                }
                return OptionalInt.empty();
            }));
            assertSame(problem, failure);
            assertEquals(0, active.get());
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }
    private static final class BlockingTargets implements Function<Cell, OptionalInt> {
        private final CountDownLatch entered = new CountDownLatch(2);
        private final CountDownLatch stopping = new CountDownLatch(2);
        private final CountDownLatch release = new CountDownLatch(1);
        private final AtomicInteger active = new AtomicInteger();

        @Override
        public OptionalInt apply(Cell target) {
            active.incrementAndGet();
            entered.countDown();
            try {
                new CountDownLatch(1).await();
            } catch (InterruptedException interrupted) {
                stopping.countDown();
                cleanup();
                Thread.currentThread().interrupt();
            } finally {
                active.decrementAndGet();
            }
            return OptionalInt.empty();
        }

        private void cleanup() {
            // Повторный interrupt не должен позволить тесту ошибочно считать работу завершённой.
            while (release.getCount() > 0) {
                try {
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException stopped) {
                    continue;
                }
            }
        }
    }

}
