package com.kniazkov.war.generation.balance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.newgame.Geography;
import com.kniazkov.war.core.newgame.MapOptions;
import com.kniazkov.war.core.newgame.MapOptions.Density;
import com.kniazkov.war.core.newgame.MapOptions.Size;
import com.kniazkov.war.core.newgame.NewGame;
import com.kniazkov.war.core.newgame.TerrainShares;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.generation.balance.BalanceResult.Failure;
import com.kniazkov.war.generation.balance.BalanceResult.Selected;
import com.kniazkov.war.generation.balance.BalanceResult.Timing;
import com.kniazkov.war.generation.content.ContentPlan;
import com.kniazkov.war.generation.content.ContentResult;
import com.kniazkov.war.generation.terrain.TerrainPlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Пределы серий и независимость от порядка завершения параллельных проверок. */
final class BalancePlanTest {
    private static final MapOptions MAP = new MapOptions(Size.SMALL, Geography.MAINLAND, TerrainShares.DEFAULT,
            Density.MEDIUM, Density.MEDIUM);
    private static final NewGame GAME = new NewGame(MAP, Side.RED, List.of(Side.RED, Side.BLUE));

    @Test
    void seventhBeatsSecondEvenWhenTheWholeBatchCompletesInReverseOrder() {
        var content = content();
        var plan = new BalancePlan(new TerrainPlan(GAME, 1), 1, i -> switch (i) {
            case 2 -> accept(i, content, 3);
            case 7 -> accept(i, content, 1);
            default -> new Attempt.Rejected(i, Failure.EXIT);
        });
        var progress = new ArrayList<Integer>();
        var selected = assertInstanceOf(Selected.class, plan.generate(reverse(), progress::add, () -> false));
        assertEquals(7, selected.number());
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), progress);
        assertEquals(selected, plan.generate());
    }

    @Test
    void ninthSuccessStillCompletesTheSecondSeries() {
        var content = content();
        var plan = new BalancePlan(new TerrainPlan(GAME, 1), 1, i ->
                i == 9 ? accept(i, content, 2) : new Attempt.Rejected(i, Failure.EXIT));
        var selected = assertInstanceOf(Selected.class, plan.generate());
        assertEquals(9, selected.number());
        assertEquals(16, selected.attempts());
    }

    @Test
    void allFailuresUseTheFirstOfTheTwoMostFrequentReasonsAndNeverStartAttempt129() {
        var calls = new AtomicInteger();
        var plan = new BalancePlan(new TerrainPlan(GAME, 1), 1, i -> {
            calls.incrementAndGet();
            return new Attempt.Rejected(i, i % 2 == 0 ? Failure.CASTLES : Failure.EXIT);
        });
        var result = plan.generate(reverse(), ignored -> { }, () -> false);
        assertEquals(new BalanceResult.Failed(128, GAME, Failure.EXIT, 64), result);
        assertEquals(128, calls.get());
    }

    @Test
    void cancellationPreventsSelectionEvenWithApprovedCandidates() {
        var content = content();
        var plan = new BalancePlan(new TerrainPlan(GAME, 1), 1, i -> accept(i, content, 1));
        var count = new AtomicInteger();
        var result = plan.generate(reverse(), count::set, () -> count.get() == 3);
        assertEquals(new BalanceResult.Cancelled(3, GAME), result);
    }

    @Test
    void duplicateCandidateDoesNotReceiveASecondTicket() {
        var content = content();
        var first = accept(2, content, 1).candidates().getFirst();
        var repeated = accept(7, content, 1).candidates().getFirst();
        var selection = new Selection();
        selection.include(first);
        selection.include(repeated);
        for (int seed = 0; seed < 20; seed++) {
            assertEquals(2, selection.choose(8, new SplittableRandom(seed)).orElseThrow().number());
        }
    }

    @Test
    void realMapIgnoresHumanColorAndUsesTheSameRollsForAllWorkers() {
        var first = new BalancePlan(GAME, 1);
        var second = new BalancePlan(new NewGame(MAP, Side.BLUE, GAME.sides()), 1);
        var a = assertInstanceOf(Selected.class, first.generate());
        var b = assertInstanceOf(Selected.class, second.generate(reverse(), ignored -> { }, () -> false));
        assertEquals(a.number(), b.number());
        assertEquals(a.variant(), b.variant());
        assertEquals(a.colors(), b.colors());
        assertEquals(a.report(), b.report());
        assertTrue(a.report().approach().orElse(Board.NEVER) >= 3);
    }

    @Test
    void eightStartsFitOnACrowdedMainlandWithoutLooseningTheThreeRoundRule() {
        var map = new MapOptions(Size.SMALL, Geography.MAINLAND, new TerrainShares(30, 50, 20, 0),
                Density.HIGH, Density.HIGH);
        var game = new NewGame(map, Side.BLUE, List.of(Side.values()));
        var result = assertInstanceOf(Selected.class, new BalancePlan(game, 93129).generate());
        assertEquals(8, result.report().starts().size());
        assertEquals(8, result.colors().stream().distinct().count());
        assertTrue(result.report().approach().orElse(Board.NEVER) >= 3);
        assertEquals(0, result.attempts() % 8);
    }

    private ContentResult.Ready content() {
        return assertInstanceOf(ContentResult.Ready.class, new ContentPlan(GAME, 1).attempt(1));
    }

    private Attempt.Accepted accept(int number, ContentResult.Ready content, int round) {
        int[][] times = {{round, Board.NEVER}, {Board.NEVER, round}};
        var ranking = new Ranking(times, times, 5, 0, 0);
        var targets = List.of(Map.of(new Cell(1, 1), Timing.of(round, round)),
                Map.of(new Cell(5, 5), Timing.of(round, round)));
        var candidate = new Candidate(number, content, 0, ranking, targets, List.of(List.of(), List.of()));
        return new Attempt.Accepted(number, List.of(candidate));
    }

    private Executor reverse() {
        var queue = new ArrayList<Runnable>();
        return task -> {
            queue.add(task);
            if (queue.size() == 8) {
                queue.reversed().forEach(Runnable::run);
                queue.clear();
            }
        };
    }
}
