package com.kniazkov.war.ui.map.vector;

import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.SCALE;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.VARIANT;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.event;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.eventually;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.DataBufferInt;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RasterSchedulerLifecycleTest {
    private static final BlockPosition FIRST = new BlockPosition(0, 0);
    private static final BlockPosition SECOND = new BlockPosition(1, 0);

    @Test
    void scaleReusesSceneButVariantAndReopenReplaceIt() throws InterruptedException {
        var painter = new RasterSchedulerFixture();
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        var source = painter.source(64, Color.GREEN);
        try {
            long original = scheduler.configure(source, VARIANT, SCALE);
            request(scheduler, original, FIRST);
            assertEquals(original, event(events));
            assertEquals(original, event(events));
            assertEquals(1, painter.preparations());
            assertEquals(1, painter.paints());
            var scale = new RasterScale(1.5, 1.5);
            long changed = scheduler.configure(source, VARIANT, scale);
            assertFalse(scheduler.current(original));
            request(scheduler, changed, FIRST);
            assertEquals(changed, event(events));
            assertEquals(1, painter.preparations());
            assertEquals(scale, scheduler.find(changed, FIRST).orElseThrow().scale());
            assertEquals(changed, scheduler.configure(source, VARIANT, scale));
            long variant = scheduler.configure(source, "changed", scale);
            request(scheduler, variant, FIRST);
            assertEquals(variant, event(events));
            assertEquals(variant, event(events));
            assertEquals(2, painter.preparations());
            scheduler.clear();
            assertEquals(0, scheduler.usedBytes());
            long reopened = scheduler.configure(source, "changed", scale);
            request(scheduler, reopened, FIRST);
            assertEquals(reopened, event(events));
            assertEquals(reopened, event(events));
            assertEquals(3, painter.preparations());
            assertEquals(4, painter.paints());
        } finally {
            scheduler.close();
            eventually(scheduler::terminated);
        }
    }

    @Test
    void delayedRasterCannotPublishAfterScaleAndVariantChanges() throws InterruptedException {
        var painter = new RasterSchedulerFixture();
        painter.hold(FIRST);
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        var source = painter.source(64, Color.GREEN);
        try {
            long original = scheduler.configure(source, VARIANT, SCALE);
            request(scheduler, original, FIRST);
            assertEquals(original, event(events));
            assertEquals(FIRST, painter.started());
            long oldReserve = scheduler.reservedBytes();
            var scale = new RasterScale(1.5, 1.5);
            long changed = scheduler.configure(source, VARIANT, scale);
            request(scheduler, changed, SECOND);
            assertEquals(SECOND, painter.started());
            assertEquals(changed, event(events));
            assertEquals(oldReserve, scheduler.reservedBytes());
            assertEquals(1, painter.preparations());
            long variant = scheduler.configure(source, "changed", scale);
            request(scheduler, variant, SECOND);
            assertEquals(variant, event(events));
            assertEquals(SECOND, painter.started());
            assertEquals(variant, event(events));
            assertEquals(2, painter.preparations());
            var latest = scheduler.find(variant, SECOND).orElseThrow();
            painter.release(FIRST);
            eventually(() -> scheduler.activeCount() == 0);
            assertEquals(0, scheduler.reservedBytes());
            assertSame(latest, scheduler.find(variant, SECOND).orElseThrow());
            assertTrue(scheduler.find(original, FIRST).isEmpty());
            assertTrue(scheduler.find(changed, SECOND).isEmpty());
            assertTrue(events.isEmpty());
        } finally {
            scheduler.close();
            painter.releaseAll();
            eventually(scheduler::terminated);
        }
    }

    @Test
    void staleScenePreparationCannotReplaceNewMap() throws InterruptedException {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var old = new RasterSource(64, variant -> {
            entered.countDown();
            awaitIgnoringInterrupt(release);
            return new PreparedRaster(RasterFixture.scene(64), RasterFixture::draw, RasterPadding.DEFAULT);
        });
        var painter = new RasterSchedulerFixture();
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            long original = scheduler.configure(old, VARIANT, SCALE);
            request(scheduler, original, FIRST);
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            long fresh = scheduler.configure(painter.source(64, Color.RED), VARIANT, SCALE);
            request(scheduler, fresh, FIRST);
            assertEquals(fresh, event(events));
            assertEquals(fresh, event(events));
            var block = scheduler.find(fresh, FIRST).orElseThrow();
            assertEquals(Color.RED.getRGB(), block.image().getRGB(0, 0));
            assertEquals(1, scheduler.activeCount());
            release.countDown();
            eventually(() -> scheduler.activeCount() == 0);
            assertSame(block, scheduler.find(fresh, FIRST).orElseThrow());
            assertTrue(events.isEmpty());
        } finally {
            scheduler.close();
            release.countDown();
            eventually(scheduler::terminated);
        }
    }

    @Test
    void failuresRetryOnlyAfterDemandChanges() throws InterruptedException {
        var preparations = new AtomicInteger();
        var renders = new AtomicInteger();
        var source = failingSource(preparations, renders);
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            long generation = scheduler.configure(source, VARIANT, SCALE);
            request(scheduler, generation, FIRST);
            assertEquals(generation, event(events));
            request(scheduler, generation, FIRST);
            assertEquals(1, preparations.get());
            assertEquals(0, scheduler.activeCount());
            request(scheduler, generation, SECOND);
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            request(scheduler, generation, SECOND);
            assertEquals(1, renders.get());
            assertEquals(0, scheduler.reservedBytes());
            assertTrue(scheduler.find(generation, SECOND).isEmpty());
            scheduler.request(generation, new RasterDemand(List.of(SECOND, FIRST), List.of()));
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            assertTrue(scheduler.find(generation, SECOND).isPresent());
            assertEquals(3, renders.get());
            assertEquals(2, preparations.get());
        } finally {
            scheduler.close();
            eventually(scheduler::terminated);
        }
    }

    private static RasterSource failingSource(AtomicInteger preparations, AtomicInteger renders) {
        return new RasterSource(64, variant -> {
            if (preparations.incrementAndGet() == 1) {
                throw new IllegalStateException("Первая подготовка");
            }
            return new PreparedRaster(RasterFixture.scene(64), (g, geometry, area, figures) -> {
                if (renders.incrementAndGet() == 1) {
                    throw new IllegalStateException("Первый растр");
                }
                RasterFixture.draw(g, geometry, area, figures);
            }, RasterPadding.DEFAULT);
        });
    }

    @Test
    void realRastersMaintainParityAfterEvictionAndWarmDemand() throws InterruptedException {
        var scene = RasterFixture.scene(64);
        var renders = new AtomicInteger();
        var source = new RasterSource(64, variant -> new PreparedRaster(scene, (g, geometry, area, figures) -> {
            renders.incrementAndGet();
            RasterFixture.draw(g, geometry, area, figures);
        }, RasterPadding.DEFAULT));
        var renderer = new BlockRasterizer(scene, RasterFixture::draw, RasterPadding.DEFAULT);
        long budget = renderer.plan(0, 0, SCALE).pixelBytes();
        var events = new LinkedBlockingQueue<Long>();
        var scheduler = new RasterScheduler(budget, events::add);
        try {
            long generation = scheduler.configure(source, VARIANT, SCALE);
            var demand = new RasterDemand(List.of(FIRST), List.of(SECOND));
            scheduler.request(generation, demand);
            assertEquals(generation, event(events));
            assertEquals(generation, event(events));
            var original = scheduler.find(generation, FIRST).orElseThrow();
            scheduler.request(generation, demand);
            assertEquals(0, scheduler.activeCount());
            assertSame(original, scheduler.find(generation, FIRST).orElseThrow());
            assertEquals(1, renders.get());
            request(scheduler, generation, SECOND);
            assertEquals(generation, event(events));
            assertTrue(scheduler.find(generation, FIRST).isEmpty());
            request(scheduler, generation, FIRST);
            assertEquals(generation, event(events));
            var rebuilt = scheduler.find(generation, FIRST).orElseThrow();
            assertArrayEquals(pixels(original), pixels(rebuilt));
            assertArrayEquals(pixels(renderer.rasterize(0, 0, SCALE)), pixels(rebuilt));
            assertEquals(3, renders.get());
            assertTrue(scheduler.usedBytes() <= budget);
        } finally {
            scheduler.close();
            eventually(scheduler::terminated);
        }
    }

    private static void request(RasterScheduler scheduler, long generation, BlockPosition position) {
        scheduler.request(generation, new RasterDemand(List.of(position), List.of()));
    }

    private static int[] pixels(RasterBlock block) {
        return ((DataBufferInt) block.image().getRaster().getDataBuffer()).getData();
    }

    private static void awaitIgnoringInterrupt(CountDownLatch latch) {
        boolean done = false;
        while (!done) {
            try {
                done = latch.await(10, TimeUnit.SECONDS);
                if (!done) {
                    throw new IllegalStateException("Тест не освободил подготовку");
                }
            } catch (InterruptedException failure) {
                // Намеренно имитируем художника, который не проверяет признак отмены.
                done = false;
            }
        }
    }
}
