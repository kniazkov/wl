package com.kniazkov.war.ui.map;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.concurrent.TimeUnit;
import javax.swing.Timer;

/** Те же FrameTimer и обработчик события, но с управляемым временем и без ожидания EDT. */
final class ControlledFrameClock {
    private long now;
    private Scheduled latest;

    FrameTimer timer(Runnable advance) {
        return new FrameTimer(advance, () -> now, this::schedule);
    }

    private Timer schedule(int delay, ActionListener listener) {
        latest = new Scheduled(delay, listener);
        return latest;
    }

    void elapse(int millis) {
        now += TimeUnit.MILLISECONDS.toNanos(millis);
    }

    int delay() {
        return latest.getDelay();
    }

    boolean running() {
        return latest != null && latest.isRunning();
    }

    void fire() {
        latest.fire();
    }

    Timer current() {
        return latest;
    }

    void stale(Timer previous) {
        ((Scheduled) previous).notifyListener();
    }

    private final class Scheduled extends Timer {
        private boolean running;
        private long due;

        Scheduled(int delay, ActionListener listener) {
            super(delay, listener);
        }

        @Override
        public void start() {
            running = true;
            due = now + TimeUnit.MILLISECONDS.toNanos(getDelay());
        }

        @Override
        public void stop() {
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        void fire() {
            if (!running) {
                throw new IllegalStateException("Нет ожидаемого кадра");
            }
            now = Math.max(now, due);
            running = false;
            notifyListener();
        }

        void notifyListener() {
            var event = new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "кадр");
            for (var listener : getActionListeners()) {
                listener.actionPerformed(event);
            }
        }
    }
}
