package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Defeat;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.ui.desk.GamePanel;
import java.awt.EventQueue;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Кадры и длительности можно проверить без ожидания таймера и без повторного запуска боя. */
final class DuelSequenceTest {
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private static final Cell TARGET = new Cell(12, 9);

    @Test
    void swordsCoverOneFighterThenRemoveAllUnsupportedAtOnce() {
        var battle = new Fight(Side.RED, TARGET, Side.BLUE, List.of(TYPES.dragon()),
                Collections.nCopies(3, TYPES.knight()), List.of(new Defeat(false, 0, List.of(1, 2))));
        var frames = new DuelSequence(battle, true, 1);
        assertEquals(1000, frames.delay());
        assertFalse(frames.crossed(false, 0));
        frames.advance();
        assertFalse(frames.crossed(false, 0));
        assertEquals(700, frames.delay());
        frames.advance();
        assertTrue(frames.crossed(false, 0));
        assertFalse(frames.crossed(true, 0));
        assertFalse(frames.vacant(false, 1));
        assertEquals(300, frames.delay());
        frames.advance();
        assertTrue(frames.finished());
        assertFalse(frames.crossed(false, 0));
        for (int i = 0; i < 3; i++) {
            assertTrue(frames.vacant(false, i));
        }
        assertFalse(frames.vacant(true, 0));
        assertEquals(5000, frames.delay());
    }

    @Test
    void speedOnlyAffectsTheDuelsAndSkippingDoesNotShortenTheResult() {
        var battle = siege(8);
        for (int speed = 0; speed < 5; speed++) {
            var frames = new DuelSequence(battle, false, speed);
            int total = 0;
            while (!frames.finished()) {
                total += frames.delay();
                frames.advance();
            }
            assertEquals(18000 >> speed, total);
            assertEquals(500, frames.delay());
            var skipped = new DuelSequence(battle, true, speed);
            skipped.result();
            assertTrue(skipped.finished());
            assertEquals(5000, skipped.delay());
            assertTrue(skipped.vacant(false, 7));
            assertFalse(skipped.vacant(true, 0));
        }
    }

    @Test
    void pauseHoldsAnAutomaticStepUntilResumeOrMenuExactlyOnce() {
        var camera = new Camera(64, TARGET);
        var playback = new Playback(camera, () -> { }, true);
        var completed = new AtomicInteger();
        playback.toggle();
        playback.ready(completed::incrementAndGet);
        assertEquals(0, completed.get());
        playback.toggle();
        assertEquals(1, completed.get());
        playback.toggle();
        playback.ready(completed::incrementAndGet);
        playback.skip();
        playback.skip();
        assertFalse(playback.held());
        assertEquals(2, completed.get());
        var regular = new Playback(camera, () -> { }, false);
        regular.toggle();
        assertFalse(regular.held());
    }

    @Test
    void cannotEliminateTheSamePlaceTwice() {
        var defeat = new Defeat(false, 0, List.of());
        assertThrows(IllegalArgumentException.class, () -> new Fight(Side.RED, TARGET, Side.BLUE,
                List.of(TYPES.knight()), Collections.nCopies(2, TYPES.spearman()), List.of(defeat, defeat)));
    }

    @Test
    void siegeFitsMinimumScreenAndEmptiesTheLowestRowFirst() throws Exception {
        EventQueue.invokeAndWait(() -> {
            var frames = new DuelSequence(siege(32), false, 1);
            var view = new BattleWindow(frames);
            var bounds = view.bounds(864, 504);
            assertTrue(new Rectangle(0, 0, 864, 504).contains(bounds));
            var panel = new GamePanel();
            panel.setSize(1152, 600);
            panel.showPage(sheet -> view.draw(sheet, true));
            var screen = new BufferedImage(1152, 600, BufferedImage.TYPE_INT_RGB);
            var g = screen.createGraphics();
            try {
                panel.paint(g);
                int top = screen.getRGB(120, 64);
                int bottom = screen.getRGB(120, 330);
                for (int i = 0; i < 17; i++) {
                    frames.advance();
                }
                panel.paint(g);
                assertEquals(top, screen.getRGB(120, 64));
                assertTrue(bottom != screen.getRGB(120, 330));
                assertEquals(screen.getRGB(bounds.x + 5, bounds.y + 5), screen.getRGB(120, 330));
                assertTrue(frames.vacant(false, 7));
                assertFalse(frames.vacant(false, 8));
            } finally {
                g.dispose();
            }
        });
    }

    private Fight siege(int count) {
        var losses = IntStream.range(0, count).mapToObj(i -> new Defeat(false, i, List.of())).toList();
        return new Fight(Side.RED, TARGET, Side.BLUE, Collections.nCopies(8, TYPES.knight()),
                Collections.nCopies(count, TYPES.spearman()), losses);
    }
}
