package com.kniazkov.war.ui.map;

import java.util.concurrent.TimeUnit;
import javax.swing.Timer;

/** Однократный таймер кадра с остановкой на время вопроса зрителю. */
final class FrameTimer {
    private final Runnable advance;
    private Timer timer;
    private long deadline;
    private int remaining;

    FrameTimer(Runnable advance) {
        this.advance = advance;
    }

    void start(int delay) {
        cancel();
        deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay);
        timer = new Timer(delay, event -> {
            if (event.getSource() == timer) {
                timer = null;
                advance.run();
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    void pause() {
        remaining = Math.max(1, (int) TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()));
        cancel();
    }

    void resume() {
        start(remaining);
    }

    void cancel() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }
}
