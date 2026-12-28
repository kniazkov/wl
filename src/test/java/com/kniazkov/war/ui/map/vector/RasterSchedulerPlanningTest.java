package com.kniazkov.war.ui.map.vector;

import java.awt.Graphics2D;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.SCALE;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.VARIANT;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.event;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.eventually;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RasterSchedulerPlanningTest {
    private static final BlockPosition FIRST = new BlockPosition(0, 0);
    private static final BlockPosition SECOND = new BlockPosition(1, 0);

    @Test
    void exactPlanWaitsForMemoryAndIsNotRecalculatedDuringRasterization() throws InterruptedException {
        var scene = RasterFixture.scene(64);
        long base = new BlockRasterizer(scene, RasterFixture::draw, RasterPadding.DEFAULT)
                .plan(0, 0, SCALE).pixelBytes();
        var painter = new DeferredPainter(base);
        var source = new RasterSource(64, style -> new PreparedRaster(scene, painter, RasterPadding.DEFAULT));
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(3 * base, events::add);
        try {
            long generation = scheduler.configure(source, VARIANT, SCALE);
            var demand = new RasterDemand(List.of(FIRST, SECOND), List.of());
            scheduler.request(generation, demand);
            assertEquals(generation, event(events));
            assertTrue(painter.firstDraw.await(10, TimeUnit.SECONDS));
            assertTrue(painter.secondPlan.await(10, TimeUnit.SECONDS));
            eventually(() -> scheduler.activeCount() == 1 && scheduler.pendingCount() == 1);
            assertEquals(2 * base, scheduler.reservedBytes());
            assertEquals(2, painter.plans.get());
            assertEquals(1, painter.draws.get());
            scheduler.request(generation, demand);
            assertEquals(2, painter.plans.get());
            painter.release.countDown();
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            eventually(() -> scheduler.activeCount() == 0);
            assertEquals(2, painter.plans.get());
            assertEquals(2, painter.draws.get());
            assertEquals(0, scheduler.reservedBytes());
            assertTrue(scheduler.find(generation, SECOND).isPresent());
            assertTrue(scheduler.usedBytes() <= 3 * base);
        } finally {
            scheduler.close();
            painter.release.countDown();
            eventually(scheduler::terminated);
        }
    }

    @Test
    void realPlanFailureIsReportedAndOnlyChangedDemandRetries() throws InterruptedException {
        var failure = new IllegalArgumentException("Ошибка оценки резерва");
        var painter = new FailingPainter(failure);
        var source = new RasterSource(64, style -> new PreparedRaster(RasterFixture.scene(64),
                painter, RasterPadding.DEFAULT));
        var events = new LinkedBlockingQueue<Long>();
        var logger = Logger.getLogger(RasterJob.class.getName());
        var reported = new AtomicReference<LogRecord>();
        var handler = reporting(reported);
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            logger.addHandler(handler);
            long generation = scheduler.configure(source, VARIANT, SCALE);
            var demand = new RasterDemand(List.of(FIRST), List.of());
            scheduler.request(generation, demand);
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            assertSame(failure, reported.get().getThrown());
            assertEquals(Level.WARNING, reported.get().getLevel());
            assertEquals(1, painter.plans.get());
            assertEquals(0, scheduler.reservedBytes());
            assertTrue(scheduler.find(generation, FIRST).isEmpty());
            scheduler.request(generation, demand);
            assertEquals(0, scheduler.activeCount());
            scheduler.request(generation, new RasterDemand(List.of(FIRST, SECOND), List.of()));
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            eventually(() -> scheduler.activeCount() == 0);
            assertEquals(3, painter.plans.get());
            assertTrue(scheduler.find(generation, FIRST).isPresent());
            assertTrue(scheduler.find(generation, SECOND).isPresent());
        } finally {
            scheduler.close();
            logger.removeHandler(handler);
            eventually(scheduler::terminated);
        }
    }

    private static Handler reporting(AtomicReference<LogRecord> record) {
        return new Handler() {
            @Override
            public void publish(LogRecord event) {
                record.set(event);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
    }

    private static final class FailingPainter implements ScenePainter {
        private final RuntimeException failure;
        private final AtomicInteger plans = new AtomicInteger();

        FailingPainter(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            if (plans.incrementAndGet() == 1) {
                throw failure;
            }
            return 0;
        }

        @Override
        public void draw(Graphics2D g, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            RasterFixture.draw(g, geometry, area, figures);
        }
    }

    private static final class DeferredPainter implements ScenePainter {
        private final long bytes;
        private final AtomicInteger plans = new AtomicInteger();
        private final AtomicInteger draws = new AtomicInteger();
        private final CountDownLatch firstDraw = new CountDownLatch(1);
        private final CountDownLatch secondPlan = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        DeferredPainter(long bytes) {
            this.bytes = bytes;
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            assertFalse(Thread.currentThread().getName().startsWith("AWT-EventQueue"));
            if (plans.incrementAndGet() == 2) {
                secondPlan.countDown();
            }
            return bytes;
        }

        @Override
        public void draw(Graphics2D g, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            if (draws.incrementAndGet() == 1) {
                firstDraw.countDown();
                try {
                    assertTrue(release.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(failure);
                }
            }
            RasterFixture.draw(g, geometry, area, figures);
        }
    }
}
