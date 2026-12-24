package com.kniazkov.war.generation.placement;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Примеры из правил распределения замков и стартовых мест между континентами. */
final class AllocationTest {
    private final Allocation allocation = new Allocation(new SplittableRandom(91L));

    @Test
    void wholeQuotasAndLargestRemaindersUseOnlyContinentalLand() {
        assertArrayEquals(new int[] {24, 8}, allocation.castles(List.of(75, 25), 32, false));
        assertArrayEquals(new int[] {8, 6}, allocation.castles(List.of(54, 36), 14, false));
        assertArrayEquals(new int[] {1, 1, 1, 1, 1}, allocation.castles(List.of(1, 2, 3, 4, 5), 5, true));
    }

    @Test
    void tiedRemaindersDoNotAlwaysFavorTheFirstIsland() {
        var results = new HashSet<Integer>();
        for (int n = 0; n < 32; n++) {
            int[] counts = allocation.castles(List.of(30, 30, 30), 14, false);
            assertEquals(2, Arrays.stream(counts).filter(count -> count == 5).count());
            assertEquals(14, Arrays.stream(counts).sum());
            results.add(Arrays.stream(counts).boxed().toList().indexOf(4));
        }
        assertEquals(3, results.size());
    }

    @Test
    void halfASeatQualifiesAndSmallQuotasAreExcludedSimultaneously() {
        assertArrayEquals(new int[] {1, 1}, allocation.starts(new int[] {12, 4}, 2, false));
        assertArrayEquals(new int[] {2, 0, 0}, allocation.starts(new int[] {8, 3, 3}, 2, false));
        assertArrayEquals(new int[] {2, 1, 0}, allocation.starts(new int[] {9, 5, 2}, 3, false));
    }

    @Test
    void selectTheMostEvenContinentSetRatherThanTheLargest() {
        assertArrayEquals(new int[] {0, 1, 1}, allocation.starts(new int[] {8, 4, 4}, 2, false));
        assertArrayEquals(new int[] {0, 1, 1}, allocation.starts(new int[] {7, 5, 4}, 2, false));
        assertArrayEquals(new int[] {0, 1, 1, 1}, allocation.starts(new int[] {9, 6, 5, 4}, 3, false));
    }

    @Test
    void largestDeficitIsRecalculatedAfterEachSeat() {
        assertArrayEquals(new int[] {6, 2}, allocation.starts(new int[] {24, 8}, 8, false));
        int[] tied = allocation.starts(new int[] {8, 8}, 5, false);
        assertEquals(5, tied[0] + tied[1]);
        assertEquals(1, Math.abs(tied[1] - tied[0]));
        int[] islands = allocation.starts(new int[] {6, 4, 2, 2, 1, 1}, 8, true);
        assertEquals(8, Arrays.stream(islands).sum());
        assertTrue(Arrays.stream(islands).allMatch(count -> count >= 1));
    }
}
