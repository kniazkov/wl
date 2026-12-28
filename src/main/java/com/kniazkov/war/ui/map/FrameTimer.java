package com.kniazkov.war.ui.map;

import java.awt.event.ActionListener;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import javax.swing.Timer;

/** Однократный таймер кадра с остановкой на время вопроса зрителю. */
final class FrameTimer {
    private final Runnable advance;
    private final LongSupplier clock;
    private final BiFunction<Integer, ActionListener, Timer> factory;
    private Timer timer;
    private long deadline;
    private int remaining;

    FrameTimer(Runnable advance) {
        this(advance, System::nanoTime, Timer::new);
    }

    FrameTimer(Runnable advance, LongSupplier clock, BiFunction<Integer, ActionListener, Timer> factory) {
        this.advance = advance;
        this.clock = clock;
        this.factory = factory;
    }

    void start(int delay) {
        cancel();
        deadline = clock.getAsLong() + TimeUnit.MILLISECONDS.toNanos(delay);
        timer = factory.apply(delay, event -> {
            if (event.getSource() == timer) {
                timer = null;
                advance.run();
            }
        });
        timer.setRepeats(false);
        timer.start();
    }

    void pause() {
        remaining = Math.max(1, (int) TimeUnit.NANOSECONDS.toMillis(deadline - clock.getAsLong()));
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
