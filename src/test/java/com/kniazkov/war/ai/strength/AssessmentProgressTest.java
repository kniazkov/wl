package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет начальное событие, реальные строки, готовые модели и мгновенный зачёт кэша. */
final class AssessmentProgressTest {
    @Test
    void exactScoresAndMonotoneCountsForEightObserversAndCachedModels() {
        var world = ForeignTimingCacheTest.world(64);
        var session = new SessionPosition(GameState.start(world, Side.RED, 19));
        var assessor = new CachedStrengthAssessment();
        for (var side : Side.values()) {
            var events = new ArrayList<AssessmentProgress>();
            var position = session.forPlayer(side);
            var score = assessor.assess(position, events::add).orElseThrow();
            assertEquals(SideStrengthPass.INSTANCE.analyze(new PositionGraph(position)), score);
            checkEvents(events);
            if (side == Side.ORANGE) {
                // Красная модель ещё не была чужой в первой оценке.
                assertTrue(events.contains(new AssessmentProgress(0, 8, 1, 2)));
            }
            if (side == Side.YELLOW) {
                // Две готовые чужие строки перенесены сразу, не имитируется отдельный шаг.
                assertTrue(events.contains(new AssessmentProgress(0, 8, 2, 2)));
                assertFalse(events.contains(new AssessmentProgress(0, 8, 1, 2)));
            }
        }
    }

    private static void checkEvents(List<AssessmentProgress> events) {
        assertEquals(new AssessmentProgress(0, 8, 0, 0), events.getFirst());
        assertEquals(new AssessmentProgress(8, 8, 0, 0), events.getLast());
        for (int index = 1; index < events.size(); index++) {
            var before = events.get(index - 1);
            var after = events.get(index);
            assertEquals(8, after.totalModels());
            assertTrue(after.models() >= before.models() && after.models() <= before.models() + 1);
            if (before.models() == after.models() && before.totalFighters() != 0) {
                assertEquals(before.totalFighters(), after.totalFighters());
                assertTrue(after.fighters() >= before.fighters());
            }
            if (after.models() > before.models()) {
                assertEquals(before.totalFighters(), before.fighters());
            }
        }
    }

    @Test
    void emptyRoundAndSingleEmptyModelHaveRealZeroCounts() {
        assertEquals(0, new AssessmentProgress(0, 0, 0, 0).totalModels());
        assertThrows(IllegalArgumentException.class, () -> new AssessmentProgress(0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentProgress(0, 1, 2, 1));
        var view = new PositionInspection(new WorldState(new WorldMapBuilder(64).build()), Side.RED);
        var timing = new ArmyTimings(view);
        var events = new ArrayList<AssessmentProgress>();
        var input = timing.capture(ArmyStrengthInput.DEFAULT_HALF_LIFE, timing::capture, events::add);
        assertTrue(input.fighters().isEmpty());
        assertEquals(List.of(new AssessmentProgress(0, 1, 0, 0), new AssessmentProgress(0, 1, 0, 0),
                new AssessmentProgress(1, 1, 0, 0)), events);
    }
}
