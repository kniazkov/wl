package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.desk.GamePanel;
import java.awt.EventQueue;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Пауза зрителя, отмена вопроса, щелчки и выход сохраняют прежнюю семантику. */
class PlaybackPauseTest {
    @Test
    void cancelObserverDialogAndResumeKeepRemainingOpeningAndDuelTime() {
        var clock = new ControlledFrameClock();
        var playback = PlaybackTempoTest.playback(clock, true);
        var done = new AtomicInteger();
        var stopped = new AtomicInteger();
        playback.begin(PlaybackTempoTest.stacks(), List.of(PlaybackTempoTest.fight(2)),
                () -> { }, done::incrementAndGet);
        clock.elapse(240);
        assertTrue(playback.pauseBattle(stopped::incrementAndGet));
        assertFalse(clock.running());
        clock.elapse(1600);
        assertTrue(playback.pauseBattle(stopped::incrementAndGet));
        assertEquals(760, clock.delay());
        clock.elapse(110);
        playback.toggle();
        assertTrue(playback.held());
        assertFalse(clock.running());
        clock.elapse(2500);
        playback.toggle();
        assertFalse(playback.held());
        assertEquals(650, clock.delay());
        clock.fire();
        assertEquals(700, clock.delay());
        clock.elapse(200);
        assertTrue(playback.pauseBattle(stopped::incrementAndGet));
        clock.elapse(700);
        assertTrue(playback.pauseBattle(stopped::incrementAndGet));
        assertEquals(500, clock.delay());
        clock.fire();
        assertEquals(300, clock.delay());
        assertEquals(0, stopped.get());
        assertEquals(0, done.get());
        playback.skip();
        assertEquals(1, done.get());
    }

    @Test
    void initialClickShowsResultAndSeparateFreshClickClosesIt() throws Exception {
        EventQueue.invokeAndWait(() -> {
            var clock = new ControlledFrameClock();
            var playback = PlaybackTempoTest.playback(clock, false);
            var done = new AtomicInteger();
            var panel = new GamePanel();
            panel.setSize(1152, 600);
            panel.showPage(playback::overlay);
            playback.begin(PlaybackTempoTest.stacks(), List.of(PlaybackTempoTest.fight(3)),
                    panel::repaint, done::incrementAndGet);
            var stale = clock.current();
            paint(panel);
            click(panel);
            assertEquals(5000, clock.delay());
            assertTrue(playback.playing());
            assertEquals(0, done.get());
            clock.stale(stale);
            assertEquals(5000, clock.delay());
            // Старый обработчик первого кадра не может закрыть результат.
            click(panel);
            assertTrue(playback.playing());
            paint(panel);
            click(panel);
            assertFalse(playback.playing());
            assertFalse(clock.running());
            assertEquals(1, done.get());
        });
    }

    @Test
    void leavingDuringOpeningOrAnyDuelFrameStopsTimerAndCompletesOnce() {
        for (int stage = 0; stage < 3; stage++) {
            var clock = new ControlledFrameClock();
            var playback = PlaybackTempoTest.playback(clock, true);
            var done = new AtomicInteger();
            playback.begin(PlaybackTempoTest.stacks(), List.of(PlaybackTempoTest.fight(2)),
                    () -> { }, done::incrementAndGet);
            for (int i = 0; i < stage; i++) {
                clock.fire();
            }
            var stale = clock.current();
            playback.skip();
            playback.skip();
            clock.stale(stale);
            assertEquals(1, done.get());
            assertFalse(playback.playing());
            assertFalse(clock.running());
        }
    }

    private static void paint(GamePanel panel) {
        var g = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            panel.paint(g);
        } finally {
            g.dispose();
        }
    }

    private static void click(GamePanel panel) {
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_PRESSED, 0, 0, 432, 252, 1, false,
                MouseEvent.BUTTON1));
        panel.dispatchEvent(new MouseEvent(panel, MouseEvent.MOUSE_RELEASED, 0, 0, 432, 252, 1, false,
                MouseEvent.BUTTON1));
    }
}
