package com.kniazkov.war.ui.map;

import java.awt.EventQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingRasterRepaintTest {
    @Test
    void coalescesSeveralWorkerMessagesAndDiscardsLateGenerationOnEdt() throws Exception {
        var generation = new AtomicLong(1);
        var calls = new AtomicInteger();
        var notifications = new SwingRasterRepaint(id -> id == generation.get(), () -> {
            assertTrue(EventQueue.isDispatchThread());
            calls.incrementAndGet();
        });
        holdEdt(() -> {
            for (int i = 0; i < 100; i++) {
                notifications.offer(1);
            }
        });
        EventQueue.invokeAndWait(() -> assertEquals(1, calls.get()));
        holdEdt(() -> {
            notifications.offer(1);
            generation.set(2);
        });
        EventQueue.invokeAndWait(() -> assertEquals(1, calls.get()));
        holdEdt(() -> {
            notifications.offer(1);
            notifications.offer(2);
        });
        EventQueue.invokeAndWait(() -> assertEquals(2, calls.get()));
        EventQueue.invokeAndWait(notifications::close);
        notifications.offer(2);
        EventQueue.invokeAndWait(() -> assertEquals(2, calls.get()));
    }

    private static void holdEdt(Runnable worker) throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        EventQueue.invokeLater(() -> {
            entered.countDown();
            SwingRasterFixture.awaitIgnoringInterrupt(release);
        });
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            worker.run();
        } finally {
            release.countDown();
        }
    }
}
