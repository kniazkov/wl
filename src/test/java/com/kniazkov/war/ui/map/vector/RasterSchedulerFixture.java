package com.kniazkov.war.ui.map.vector;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

final class RasterSchedulerFixture {
    static final RasterScale SCALE = new RasterScale(1, 1);
    static final RasterPadding PADDING = new RasterPadding(0, 2);
    static final String VARIANT = "test";
    private final BlockingQueue<BlockPosition> started = new LinkedBlockingQueue<>();
    private final ConcurrentHashMap<BlockPosition, CountDownLatch> gates = new ConcurrentHashMap<>();
    private final Set<BlockPosition> ignoredInterrupts = ConcurrentHashMap.newKeySet();
    private final AtomicInteger preparations = new AtomicInteger();
    private final AtomicInteger paints = new AtomicInteger();

    RasterSource source(int size, Color color) {
        return new RasterSource(size, variant -> {
            preparations.incrementAndGet();
            var scene = RasterFixture.scene(size);
            return new PreparedRaster(scene, (g, geometry, area, figures) -> {
                var position = new BlockPosition((int) Math.round(area.left() / 16),
                        (int) Math.round(area.top() / 16));
                paints.incrementAndGet();
                started.add(position);
                var gate = gates.get(position);
                if (gate != null) {
                    awaitIgnoringInterrupt(gate, position);
                }
                g.setColor(color);
                g.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
            }, PADDING);
        });
    }

    void hold(BlockPosition position) {
        gates.put(position, new CountDownLatch(1));
    }

    void release(BlockPosition position) {
        gates.get(position).countDown();
    }

    void releaseAll() {
        gates.values().forEach(CountDownLatch::countDown);
    }

    BlockPosition started() throws InterruptedException {
        return event(started);
    }

    int paints() {
        return paints.get();
    }

    int preparations() {
        return preparations.get();
    }

    boolean interrupted(BlockPosition position) {
        return ignoredInterrupts.contains(position);
    }

    private void awaitIgnoringInterrupt(CountDownLatch gate, BlockPosition position) {
        boolean done = false;
        while (!done) {
            try {
                done = gate.await(10, TimeUnit.SECONDS);
                if (!done) {
                    throw new IllegalStateException("Тест не освободил работника");
                }
            } catch (InterruptedException failure) {
                ignoredInterrupts.add(position);
            }
        }
    }

    static <T> T event(BlockingQueue<T> events) throws InterruptedException {
        var value = events.poll(10, TimeUnit.SECONDS);
        assertNotNull(value, "Не пришло ожидаемое событие");
        return value;
    }

    static void eventually(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(1);
        }
        assertTrue(condition.getAsBoolean());
    }
}
