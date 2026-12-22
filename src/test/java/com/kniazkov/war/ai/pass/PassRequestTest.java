package com.kniazkov.war.ai.pass;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PositionKey;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Проверки передачи расчёта от рабочего потока владельцу позиции.
 */
final class PassRequestTest {
    private static final UUID SESSION = new UUID(0, 1);
    private static final PositionKey POSITION = new PositionKey(SESSION, 7, Side.RED);
    private final PassRequest<List<Integer>> request = new PassRequest<>(POSITION, List.of(2, 2, 2));

    @Test
    void acceptsEquivalentKey() {
        Pass<List<Integer>, Integer> cost = steps -> steps.stream().mapToInt(Integer::intValue).sum();
        PositionKey same = new PositionKey(SESSION, 7, Side.RED);
        assertEquals(6, request.run(cost).valueFor(same).orElseThrow());
    }

    @Test
    void rejectsAnotherObserver() {
        PositionKey other = new PositionKey(SESSION, 7, Side.BLUE);
        assertTrue(request.run(List::getFirst).valueFor(other).isEmpty());
    }

    @Test
    void rejectsAnOlderRevisionInTheSameRound() {
        PositionKey changed = new PositionKey(SESSION, 8, Side.RED);
        assertTrue(request.run(List::getFirst).valueFor(changed).isEmpty());
    }

    @Test
    void rejectsLateResultAfterReload() {
        PositionKey reloaded = new PositionKey(new UUID(0, 2), 7, Side.RED);
        assertTrue(request.run(List::getFirst).valueFor(reloaded).isEmpty());
    }

    @Test
    void distinguishesNoPathFromStaleResult() {
        PassResult<Optional<Integer>> noPath = request.run(steps -> Optional.empty());
        assertEquals(Optional.of(Optional.empty()), noPath.valueFor(POSITION));
    }

    @Test
    void propagatesPassFailure() {
        IllegalStateException failure = new IllegalStateException();
        Pass<List<Integer>, Integer> broken = steps -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalStateException.class, () -> request.run(broken)));
    }

    @Test
    void rejectsMissingData() {
        assertThrows(NullPointerException.class, () -> new PassRequest<>(null, List.of()));
        assertThrows(NullPointerException.class, () -> new PassRequest<>(POSITION, null));
        assertThrows(NullPointerException.class, () -> request.run(steps -> null));
    }
}
