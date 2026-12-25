package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.view.MarchStage.Leg;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравниваем места разворотов независимо от промежуточных остановок. */
final class RepeatedRouteTest {
    @Test
    void distinguishesTwoCircuitsFromOneOrAChangedSequence() {
        assertTrue(repetition("AB", 'A').isEmpty());
        assertTrue(repetition("ABAB", 'C').isEmpty());
        assertTrue(repetition("DABCDACBD", 'A').isEmpty());
        assertEquals(Optional.of(target(2)), repetition("ABAB", 'A'));
        assertEquals(Optional.of(target(5)), repetition("DABCDABCD", 'A'));
        assertEquals(Optional.of(target(4)), repetition("ABABAB", 'A'));
        assertEquals(Optional.of(target(4)), repetition("ABACABAC", 'A'));
    }

    @Test
    void findsTheSamePeriodsAsDirectComparisonForShortPaths() {
        for (int bits = 0; bits < 512; bits++) {
            var points = new StringBuilder("A");
            for (int i = 0; i < 9; i++) {
                int next = (points.charAt(i) - 'A' + 1 + ((bits >> i) & 1)) % 3;
                points.append((char) ('A' + next));
            }
            String path = points.toString();
            assertEquals(expected(path), repetition(path.substring(0, 9), path.charAt(9)), path);
        }
    }

    private Optional<Cell> expected(String path) {
        int last = path.length() - 1;
        for (int d = 2; 2 * d <= last; d++) {
            if (path.regionMatches(last - 2 * d, path, last - d, d + 1)) {
                return Optional.of(target(last - d));
            }
        }
        return Optional.empty();
    }

    private Optional<Cell> repetition(String path, char end) {
        List<Leg> legs = new ArrayList<>();
        for (int i = 0; i < path.length(); i++) {
            legs.add(new Leg(new Cell(path.charAt(i), 1), target(i)));
        }
        return RepeatedRoute.departure(legs, new Cell(end, 1));
    }

    private Cell target(int number) {
        return new Cell(number, 2);
    }
}
