package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockPosition;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterDemand;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RasterScheduler;
import com.kniazkov.war.ui.map.vector.RasterSource;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RasterPlanCancellationTest {
    private static final BlockPosition FIRST = new BlockPosition(0, 0);
    private static final BlockPosition SECOND = new BlockPosition(1, 0);
    private static final RasterScale SCALE = new RasterScale(1, 1);

    @Test
    void closeOnEdtInterruptsActualMountainPlanningWithoutWaiting() throws Exception {
        var painter = new PlanGate();
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        var uncaught = new AtomicReference<Throwable>();
        var previous = capture(uncaught);
        try {
            long generation = scheduler.configure(source(painter), "новый", SCALE);
            scheduler.request(generation, new RasterDemand(List.of(FIRST), List.of()));
            assertEquals(generation, event(events));
            assertTrue(painter.entered.await(10, TimeUnit.SECONDS));
            var closed = new CompletableFuture<Void>();
            SwingUtilities.invokeLater(() -> {
                scheduler.close();
                closed.complete(null);
            });
            closed.get(2, TimeUnit.SECONDS);
            assertFalse(scheduler.current(generation));
            eventuallyTerminated(scheduler);
            var cancellation = painter.cancellation.get();
            assertNotNull(cancellation, "Планирование должно выйти через настоящий checkpoint гор");
            assertTrue(List.of(cancellation.getStackTrace()).stream()
                    .anyMatch(frame -> frame.getClassName().endsWith("MountainIndex")));
            assertNull(uncaught.get());
            assertTrue(events.isEmpty());
        } finally {
            painter.release.countDown();
            scheduler.close();
            eventuallyTerminated(scheduler);
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    @Test
    void interruptedOldWorkersCannotCancelFreshGenerationPlanning() throws Exception {
        var painter = new DrawGate();
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        var source = source(painter);
        var uncaught = new AtomicReference<Throwable>();
        var previous = capture(uncaught);
        try {
            long old = scheduler.configure(source, "новый", SCALE);
            scheduler.request(old, new RasterDemand(List.of(FIRST, SECOND), List.of()));
            assertEquals(old, event(events));
            assertTrue(painter.entered.await(10, TimeUnit.SECONDS));
            long before = scheduler.reservedBytes();
            assertTrue(before > 0);
            long fresh = scheduler.configure(source, "новый", new RasterScale(.5, .5));
            scheduler.request(fresh, new RasterDemand(List.of(FIRST, SECOND), List.of()));
            assertEquals(before, scheduler.reservedBytes());
            assertEquals(2, scheduler.activeCount());
            painter.release.countDown();
            assertEquals(fresh, freshEvent(events, uncaught));
            assertEquals(fresh, freshEvent(events, uncaught));
            assertTrue(scheduler.find(fresh, FIRST).isPresent());
            assertTrue(scheduler.find(fresh, SECOND).isPresent());
            assertTrue(scheduler.find(old, FIRST).isEmpty());
            assertNull(uncaught.get());
        } finally {
            painter.release.countDown();
            scheduler.close();
            eventuallyTerminated(scheduler);
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }

    private static Thread.UncaughtExceptionHandler capture(AtomicReference<Throwable> failures) {
        var previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            if (thread.getName().startsWith("wl-raster-")) {
                failures.compareAndSet(null, failure);
            } else if (previous != null) {
                previous.uncaughtException(thread, failure);
            }
        });
        return previous;
    }

    private static long event(LinkedBlockingQueue<Long> events) throws InterruptedException {
        var value = events.poll(15, TimeUnit.SECONDS);
        assertNotNull(value, "Нет события актуального поколения");
        return value;
    }

    private static long freshEvent(LinkedBlockingQueue<Long> events, AtomicReference<Throwable> uncaught)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            if (uncaught.get() != null) {
                throw new AssertionError("Необработанное исключение работника", uncaught.get());
            }
            var value = events.poll(100, TimeUnit.MILLISECONDS);
            if (value != null) {
                return value;
            }
        }
        throw new AssertionError("Нет события актуального поколения");
    }

    private static void eventuallyTerminated(RasterScheduler scheduler) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!scheduler.terminated() && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(2);
        }
        assertTrue(scheduler.terminated());
        assertEquals(0, scheduler.activeCount());
        assertEquals(0, scheduler.reservedBytes());
        assertEquals(0, scheduler.usedBytes());
    }

    private static RasterSource source(Gate gate) {
        return new RasterSource(64, variant -> {
            var map = new WorldMapBuilder(64).terrain(new Cell(7, 7), Terrain.MOUNTAINS)
                    .terrain(new Cell(20, 7), Terrain.MOUNTAINS).build();
            var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
            gate.delegate = prepared.painter();
            return new PreparedRaster(prepared.scene(), gate, prepared.padding());
        });
    }

    private abstract static class Gate implements ScenePainter {
        protected ScenePainter delegate;
        final CountDownLatch release = new CountDownLatch(1);

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return delegate.scratchBytes(padded, area);
        }

        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            delegate.draw(pen, geometry, area, figures);
        }

        void awaitRelease() {
            boolean interrupted = false;
            try {
                while (release.getCount() > 0) {
                    try {
                        if (!release.await(10, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Тест не освободил работника");
                        }
                    } catch (InterruptedException failure) {
                        interrupted = true;
                        break;
                    }
                }
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private static final class PlanGate extends Gate {
        final CountDownLatch entered = new CountDownLatch(1);
        final AtomicReference<CancellationException> cancellation = new AtomicReference<>();

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            entered.countDown();
            awaitRelease();
            try {
                return super.scratchBytes(padded, area);
            } catch (CancellationException failure) {
                cancellation.set(failure);
                throw failure;
            }
        }
    }

    private static final class DrawGate extends Gate {
        final CountDownLatch entered = new CountDownLatch(2);
        private final AtomicInteger renders = new AtomicInteger();

        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            if (renders.incrementAndGet() <= 2) {
                entered.countDown();
                // Старый художник сохраняет interrupt вплоть до finally задачи.
                awaitIgnoringInterrupt();
            } else {
                super.draw(pen, geometry, area, figures);
            }
        }

        private void awaitIgnoringInterrupt() {
            boolean interrupted = false;
            while (release.getCount() > 0) {
                try {
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Тест не освободил художника");
                    }
                } catch (InterruptedException failure) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
