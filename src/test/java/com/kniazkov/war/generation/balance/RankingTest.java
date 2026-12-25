package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.side.Side;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.generation.balance.Board.NEVER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки из раздела о разных целях, ходе соперника и порядке критериев. */
final class RankingTest {
    @Test
    void earlyMatchingMustBeSolvedAgainEvenIfBothFinalTargetsComeLater() {
        int[][] times = {{1, 4}, {3, NEVER}};
        assertEquals(new Matching(2, 4, 1), Matching.find(times, 2));
        assertEquals(new Matching(2, 1, 2), Matching.find(new int[][] {{1, 1}, {1, NEVER}}, 2));
        assertEquals(new Matching(1, 1, 1), Matching.find(new int[][] {{1}, {1}}, 2));
    }

    @Test
    void riskyAttackIsEnoughToInterceptButCannotEarnPriority() {
        int[][] any = {{1, 1}, {1, NEVER}};
        int[][] likely = {{2, 1}, {1, NEVER}};
        var turns = new Initiative(any, likely, 2);
        var redFirst = List.of(Side.RED, Side.BLUE);
        assertEquals(1, turns.choices());
        assertEquals(2, turns.early());
        assertEquals(NEVER, turns.priority(1, redFirst));
        assertEquals(1, turns.priority(1, redFirst.reversed()));
        assertEquals(redFirst.reversed(), turns.colors(redFirst, new SplittableRandom(12)));
    }

    @Test
    void eightIsolatedPlayersHaveNoInventedDeadlinesOrFavoriteColors() {
        var row = new int[] {NEVER};
        int[][] none = {row, row, row, row, row, row, row, row};
        var ranking = new Ranking(none, none, NEVER, 0, 0);
        assertEquals(40320, ranking.initiative.choices());
        assertEquals(0, ranking.initiative.early());
        assertEquals(0, ranking.initiative.total());
        assertTrue(ranking.compareTo(new Ranking(none, none, 14, 0, 0)) > 0);
        assertTrue(ranking.compareTo(new Ranking(none, none, NEVER, 1, 0)) > 0);
        assertTrue(ranking.compareTo(new Ranking(none, none, NEVER, 0, 1)) > 0);
    }

    @Test
    void threeDistinctEarlyTargetsBeatFewerEvenWithMoreElephantsAndBlockedSites() {
        int[][] fast = {{1, NEVER, NEVER}, {NEVER, 1, NEVER}, {2, NEVER, 2}};
        int[][] late = {{1, NEVER, NEVER}, {NEVER, 1, NEVER}, {2, NEVER, 5}};
        var first = new Ranking(fast, fast, 3, 4, 1);
        var second = new Ranking(late, late, 6, 0, 0);
        assertTrue(first.compareTo(second) > 0);
        assertTrue(second.compareTo(first) < 0);
    }
}
