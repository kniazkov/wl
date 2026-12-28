package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.event.MoveEvent.Defeat;
import com.kniazkov.war.core.event.MoveEvent.Fight;
import com.kniazkov.war.core.event.MoveEvent.Walk;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка настоящего расписания показа на управляемых часах. */
class PlaybackTempoTest {
    private static final List<Integer> WALK_DELAYS = List.of(667, 333, 167, 83, 42);
    private static final List<Integer> DUEL_DELAYS = List.of(2000, 1000, 500, 250, 125);

    @Test
    void allFiveSpeedsPreserveMovementAndDoubleNominalDuelTimeWithoutDrift() {
        for (int speed = 0; speed < 5; speed++) {
            var clock = new ControlledFrameClock();
            var playback = playback(clock, false);
            for (int i = 0; i < (speed + 4) % 5; i++) {
                playback.faster();
            }
            var done = new AtomicInteger();
            playback.begin(stacks(), List.of(walk(), fight(8)), () -> { }, done::incrementAndGet);
            verifyWalk(clock, speed);
            verifyBattle(clock, speed);
            assertEquals(5000, clock.delay());
            clock.fire();
            assertEquals(1, done.get());
            assertFalse(playback.playing());
            assertFalse(clock.running());
        }
    }

    private static void verifyWalk(ControlledFrameClock clock, int speed) {
        // Начало участка и оба фактических шага используют прежнюю задержку.
        for (int i = 0; i < 3; i++) {
            assertEquals(WALK_DELAYS.get(speed), clock.delay());
            clock.fire();
        }
    }

    private static void verifyBattle(ControlledFrameClock clock, int speed) {
        int interval = DUEL_DELAYS.get(speed);
        assertEquals(interval, clock.delay());
        clock.fire();
        int elapsed = 0;
        for (int i = 0; i < 8; i++) {
            int start = (i * 2000) >> speed;
            int middle = (i * 2000 + 1400) >> speed;
            int end = ((i + 1) * 2000) >> speed;
            assertEquals(middle - start, clock.delay());
            elapsed += clock.delay();
            clock.fire();
            assertEquals(end - middle, clock.delay());
            elapsed += clock.delay();
            clock.fire();
        }
        // Прежние 8 дуэлей: 8000 >> speed, в точности удвоены, включая 8×.
        assertEquals(2 * (8000 >> speed), elapsed);
        assertEquals(8 * interval, elapsed);
    }

    @Test
    void newSpeedAffectsNextMovementStepAndNextFightButNotCurrentFight() {
        var clock = new ControlledFrameClock();
        var playback = playback(clock, true);
        var done = new AtomicInteger();
        playback.begin(stacks(), List.of(fight(1), walk(), fight(1)), () -> { }, done::incrementAndGet);
        assertEquals(1000, clock.delay());
        playback.faster();
        assertEquals(1000, clock.delay());
        clock.fire();
        assertEquals(700, clock.delay());
        clock.fire();
        assertEquals(300, clock.delay());
        clock.fire();
        assertEquals(500, clock.delay());
        clock.fire();
        assertEquals(167, clock.delay());
        playback.faster();
        assertEquals(167, clock.delay());
        clock.fire();
        assertEquals(83, clock.delay());
        clock.fire();
        assertEquals(83, clock.delay());
        clock.fire();
        assertEquals(250, clock.delay());
        clock.fire();
        assertEquals(175, clock.delay());
        clock.fire();
        assertEquals(75, clock.delay());
        clock.fire();
        assertEquals(500, clock.delay());
        clock.fire();
        assertEquals(1, done.get());
        assertFalse(playback.playing());
        assertTrue(playback.tempo().equals("4×"));
    }

    static Playback playback(ControlledFrameClock clock, boolean spectator) {
        return new Playback(new Camera(64, ComparisonGameFixture.HOME), () -> { }, spectator, clock::timer);
    }

    static MapStacks stacks() {
        var initial = new SessionPosition(ComparisonGameFixture.game(Optional.of(Side.RED)));
        return new MapStacks(initial.screen().inspection());
    }

    static Walk walk() {
        return new Walk(Side.RED, ComparisonGameFixture.FIELD, List.of(UnitCatalog.V1.spearman()),
                List.of(new Cell(7, 3), new Cell(8, 3)));
    }

    static Fight fight(int count) {
        var losses = IntStream.range(0, count).mapToObj(i -> new Defeat(false, i, List.of())).toList();
        return new Fight(Side.RED, new Cell(9, 3), Side.BLUE, List.of(UnitCatalog.V1.dragon()),
                Collections.nCopies(count, UnitCatalog.V1.spearman()), losses);
    }
}
