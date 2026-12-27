package com.kniazkov.war.ui.map.vector;

import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.SCALE;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.VARIANT;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.event;
import static com.kniazkov.war.ui.map.vector.RasterSchedulerFixture.eventually;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.jupiter.api.Test;

class RasterSchedulerTest {
    @Test
    void prioritizesVisibleDeduplicatesAndReplacesDemand() throws InterruptedException {
        var painter = new RasterSchedulerFixture();
        var events = new LinkedBlockingQueue<Long>();
        var a = new BlockPosition(0, 0);
        var b = new BlockPosition(1, 0);
        var c = new BlockPosition(2, 0);
        var neighbor = new BlockPosition(3, 0);
        var jump = new BlockPosition(0, 2);
        var other = new BlockPosition(1, 2);
        for (var position : List.of(a, b, c, neighbor, jump, other)) {
            painter.hold(position);
        }
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            long generation = scheduler.configure(painter.source(64, Color.BLUE), VARIANT, SCALE);
            var first = new RasterDemand(List.of(a, b, a, c), List.of(a, neighbor, neighbor));
            scheduler.request(generation, first);
            assertEquals(generation, event(events));
            assertEquals(Set.of(a, b), Set.of(painter.started(), painter.started()));
            assertEquals(2, scheduler.activeCount());
            assertEquals(2, scheduler.pendingCount());
            scheduler.request(generation, first);
            painter.release(a);
            assertEquals(generation, event(events));
            assertEquals(c, painter.started());
            jump(scheduler, painter, events, generation, List.of(b, c), List.of(jump, other));
            assertEquals(5, painter.paints());
            assertEquals(1, painter.preparations());
        } finally {
            scheduler.close();
            painter.releaseAll();
            eventually(scheduler::terminated);
        }
    }

    private static void jump(RasterScheduler scheduler, RasterSchedulerFixture painter,
                             LinkedBlockingQueue<Long> events, long generation,
                             List<BlockPosition> canceled, List<BlockPosition> next) throws InterruptedException {
        var b = canceled.get(0);
        var c = canceled.get(1);
        var jump = next.get(0);
        var other = next.get(1);
        long reserved = scheduler.reservedBytes();
        var demand = new RasterDemand(next, List.of());
        scheduler.request(generation, demand);
        assertEquals(reserved, scheduler.reservedBytes());
        assertEquals(2, scheduler.activeCount());
        eventually(() -> painter.interrupted(b) && painter.interrupted(c));
        painter.release(b);
        assertEquals(jump, painter.started());
        painter.release(c);
        assertEquals(other, painter.started());
        painter.release(jump);
        painter.release(other);
        assertEquals(generation, event(events));
        assertEquals(generation, event(events));
        eventually(() -> scheduler.activeCount() == 0);
        assertTrue(scheduler.find(generation, b).isEmpty());
        assertTrue(scheduler.find(generation, c).isEmpty());
        var ready = scheduler.find(generation, jump).orElseThrow();
        scheduler.request(generation, demand);
        assertSame(ready, scheduler.find(generation, jump).orElseThrow());
        assertEquals(0, scheduler.activeCount());
        assertTrue(events.isEmpty());
    }

    @Test
    void oldMapCannotPublishAfterNewMapEvenWhenInterruptIgnored() throws InterruptedException {
        var oldPainter = new RasterSchedulerFixture();
        var newPainter = new RasterSchedulerFixture();
        var events = new LinkedBlockingQueue<Long>();
        var first = new BlockPosition(0, 0);
        var second = new BlockPosition(1, 0);
        oldPainter.hold(first);
        oldPainter.hold(second);
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            long old = scheduler.configure(oldPainter.source(64, Color.BLUE), VARIANT, SCALE);
            scheduler.request(old, new RasterDemand(List.of(first, second), List.of()));
            assertEquals(old, event(events));
            assertEquals(Set.of(first, second), Set.of(oldPainter.started(), oldPainter.started()));
            long bytes = scheduler.reservedBytes();
            long fresh = scheduler.configure(newPainter.source(64, Color.RED), VARIANT, SCALE);
            scheduler.request(fresh, new RasterDemand(List.of(first), List.of()));
            assertEquals(bytes, scheduler.reservedBytes());
            assertEquals(2, scheduler.activeCount());
            oldPainter.release(first);
            assertEquals(fresh, event(events));
            assertEquals(first, newPainter.started());
            assertEquals(fresh, event(events));
            var ready = scheduler.find(fresh, first).orElseThrow();
            assertEquals(Color.RED.getRGB(), ready.image().getRGB(0, 0));
            assertTrue(scheduler.find(old, first).isEmpty());
            assertFalse(scheduler.current(old));
            assertTrue(scheduler.reservedBytes() > 0);
            oldPainter.release(second);
            eventually(() -> scheduler.activeCount() == 0);
            assertEquals(0, scheduler.reservedBytes());
            assertSame(ready, scheduler.find(fresh, first).orElseThrow());
            assertTrue(events.isEmpty());
        } finally {
            scheduler.close();
            oldPainter.releaseAll();
            newPainter.releaseAll();
            eventually(scheduler::terminated);
        }
    }

    @Test
    void hardQueueAndWorkerBoundsRemainDuringClose() throws InterruptedException {
        var painter = new RasterSchedulerFixture();
        var events = new LinkedBlockingQueue<Long>();
        var positions = new ArrayList<BlockPosition>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                positions.add(new BlockPosition(x, y));
            }
        }
        positions.forEach(painter::hold);
        var scheduler = new RasterScheduler(RasterCache.DEFAULT_BUDGET, events::add);
        try {
            long generation = scheduler.configure(painter.source(256, Color.BLUE), VARIANT, SCALE);
            scheduler.request(generation, new RasterDemand(positions, List.of()));
            assertEquals(generation, event(events));
            assertEquals(Set.of(positions.get(0), positions.get(1)), Set.of(painter.started(), painter.started()));
            assertEquals(RasterScheduler.MAX_PENDING, scheduler.pendingCount());
            assertEquals(2, scheduler.activeCount());
            long reserve = scheduler.reservedBytes();
            assertTrue(reserve > 0 && reserve <= RasterCache.DEFAULT_BUDGET);
            scheduler.close();
            assertFalse(scheduler.current(generation));
            assertEquals(0, scheduler.pendingCount());
            assertEquals(reserve, scheduler.usedBytes());
            assertFalse(scheduler.terminated());
            painter.releaseAll();
            eventually(scheduler::terminated);
            assertEquals(0, scheduler.usedBytes());
            assertEquals(0, scheduler.activeCount());
            assertEquals(2, painter.paints());
            assertTrue(events.isEmpty());
        } finally {
            scheduler.close();
            painter.releaseAll();
            eventually(scheduler::terminated);
        }
    }
}
