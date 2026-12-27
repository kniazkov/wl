package com.kniazkov.war.ui.map;

import java.awt.EventQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongPredicate;

/** Передаёт только последнее сообщение работника в очередь Swing без ожидания или блокировки. */
final class SwingRasterRepaint {
    private final AtomicLong newest = new AtomicLong();
    private final AtomicBoolean posted = new AtomicBoolean();
    private LongPredicate current;
    private Runnable repaint;

    SwingRasterRepaint(LongPredicate current, Runnable repaint) {
        this.current = current;
        this.repaint = repaint;
    }

    void offer(long generation) {
        newest.set(generation);
        post();
    }

    private void post() {
        if (posted.compareAndSet(false, true)) {
            EventQueue.invokeLater(this::deliver);
        }
    }

    private void deliver() {
        long generation = newest.getAndSet(0);
        posted.set(false);
        // Если новое сообщение пришло между обменом и снятием флага, не теряем его.
        if (newest.get() != 0) {
            post();
        }
        if (current != null && current.test(generation)) {
            repaint.run();
        }
    }

    void close() {
        current = null;
        repaint = null;
        newest.set(0);
    }
}
