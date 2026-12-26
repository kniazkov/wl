package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.SeriesAction;
import com.kniazkov.war.ai.offense.OffensePass;
import com.kniazkov.war.ai.offense.OffenseQuery;
import com.kniazkov.war.ai.offense.OffenseResult;
import com.kniazkov.war.ai.offense.OffensiveBudget;
import com.kniazkov.war.ai.offense.StrikeStatus;
import com.kniazkov.war.ai.offense.TargetSeries;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.series.SeriesPass;
import com.kniazkov.war.ai.series.SeriesQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P14: объединённые предложения до выбора и нормировки. */
final class OffenseTest {
    private static final Cell FIRST = new Cell(27, 28);
    private static final Cell SECOND = new Cell(28, 27);
    private static final Cell THIRD = new Cell(30, 28);
    private static final Cell FIELD = new Cell(11, 10);

    @Test
    void independentMandatoryBudgetKeepsBothOrdersAndExactConditionalMass() {
        var game = Orders.start(world(false));
        var snapshot = game.snapshot();
        var position = StrikeSeriesTest.model(game);
        var result = generate(position, 0, 2, 0, 8);
        var castle = search(result, Orders.ENEMY);
        var field = search(result, FIELD);
        assertEquals(0, field.attempts().size());
        assertTrue(field.omitted().signum() > 0);
        assertTrue(castle.count(StrikeStatus.AVAILABLE).signum() > 0);
        var a = StrikeSeriesTest.refs(position, FIRST);
        var b = StrikeSeriesTest.refs(position, SECOND);
        assertTrue(castle.attempts().stream().anyMatch(attempt -> attempt.status() == StrikeStatus.AVAILABLE
                && attempt.action().waves().equals(List.of(a, b))));
        assertTrue(castle.attempts().stream().anyMatch(attempt -> attempt.status() == StrikeStatus.AVAILABLE
                && attempt.action().waves().equals(List.of(b, a))));
        for (var attempt : castle.attempts()) {
            if (attempt.status() == StrikeStatus.AVAILABLE) {
                checkMass(position, attempt.action());
                assertTrue(attempt.proposal().orElseThrow().requiredTargets().contains(Orders.ENEMY));
            }
        }
        assertEquals(result.proposals().size(), result.actions().size());
        assertEquals(result.proposals().size(),
                result.proposals().stream().map(item -> item.plan()).distinct().count());
        assertTrue(result.proposals().size() > result.singles().proposals().size());
        assertEquals(snapshot, game.snapshot());
        assertEquals(result, generate(StrikeSeriesTest.model(Orders.start(world(true))), 0, 2, 0, 8));
    }

    @Test
    void generatedTwoWaveOrderMatchesActualGameAfterFirstFailure() {
        var world = world(false);
        var position = StrikeSeriesTest.model(Orders.start(world));
        var result = generate(position, 0, 2, 0, 8);
        var a = StrikeSeriesTest.refs(position, FIRST);
        var b = StrikeSeriesTest.refs(position, SECOND);
        var action = search(result, Orders.ENEMY).attempts().stream()
                .filter(attempt -> attempt.action().waves().equals(List.of(a, b)))
                .findFirst().orElseThrow().action();
        var predicted = (ActionEvaluation.Available) action.evaluate(ActionContext.start(position));
        var first = world.troops().stackAt(FIRST).orElseThrow().members().getFirst();
        var second = world.troops().stackAt(SECOND).orElseThrow().members().getFirst();
        boolean retried = false;
        for (int seed = 1; seed <= 64 && !retried; seed++) {
            var funded = world.economy().credit(Side.RED, 2000).economy().credit(Side.BLUE, 2000);
            var game = Orders.advance(GameState.start(funded, Side.RED, seed));
            var after = Orders.apply(game, Orders.to(Orders.ENEMY, first));
            if (after.world().castles().at(Orders.ENEMY).owner() != Side.RED) {
                after = Orders.apply(after, Orders.to(Orders.ENEMY, second));
                retried = true;
            }
            var actual = after;
            assertTrue(predicted.branches().stream().anyMatch(branch ->
                    branch.position().ownerAt(Orders.ENEMY).orElseThrow()
                            == actual.world().castles().at(Orders.ENEMY).owner()
                            && branch.position().roster().fighter(a.iterator().next()).isPresent()
                            == actual.world().unit(first).isPresent()
                            && branch.position().roster().fighter(b.iterator().next()).isPresent()
                            == actual.world().unit(second).isPresent()));
        }
        assertTrue(retried);
    }

    @Test
    void availablePrefixCanBeExtendedToThreeDistinctWaves() {
        var base = world(false);
        var world = base.troops().add(TYPES.catapult(), Side.RED, THIRD).state();
        var position = StrikeSeriesTest.model(Orders.start(world));
        var result = generate(position, 0, 3, 0, 12);
        var series = search(result, Orders.ENEMY);
        assertTrue(series.attempts().stream().anyMatch(item -> item.status() == StrikeStatus.AVAILABLE
                && item.action().waves().size() == 3 && item.action().waves().stream().distinct().count() == 3));
        assertTrue(series.omitted().signum() > 0);
        assertTrue(series.longerOmitted());
        // Порядки и префиксы с лишней неисполненной попыткой могут совпасть канонически.
        assertEquals(result.proposals().size(),
                result.proposals().stream().map(item -> item.plan()).distinct().count());
    }

    @Test
    void protectedSurvivorCanBeRepeatedButCannotRestoreSpentPoints() {
        var a = Orders.world().troops().add(TYPES.knight(), Side.RED, FIRST);
        var b = a.state().troops().add(TYPES.knight(), Side.BLUE, Orders.ENEMY);
        var base = StrikeSeriesTest.model(Orders.start(b.state()));
        var ref = base.roster().stack(FIRST).getFirst();
        var protectedUnit = ref.model().withBonuses(List.of(Bonus.INVULNERABILITY));
        var position = base.advance(ProjectionDelta.movement(List.of(new PlacedFighter(
                protectedUnit.withRemainingMovement(4), FIRST))));
        var result = generate(position, 0, 1, 0, 2);
        var attempts = search(result, Orders.ENEMY);
        var repeat = attempts.attempts().getFirst();
        assertEquals(StrikeStatus.AVAILABLE, repeat.status());
        assertEquals(List.of(Set.of(ref.reference()), Set.of(ref.reference())), repeat.action().waves());
        checkMass(position, repeat.action());
        assertEquals(2, attempts.count(StrikeStatus.AVAILABLE).intValueExact());
        assertEquals(1, result.proposals().stream().filter(item -> item.plan().steps().getFirst().detail()
                .startsWith("series:")).count());
        var exhausted = base.advance(ProjectionDelta.movement(List.of(new PlacedFighter(
                protectedUnit.withRemainingMovement(2), FIRST))));
        var rejected = search(generate(exhausted, 0, 1, 0, 2), Orders.ENEMY);
        assertEquals(BigInteger.ONE, rejected.count(StrikeStatus.IMPOSSIBLE));
        assertEquals(BigInteger.ZERO, rejected.count(StrikeStatus.AVAILABLE));
        assertFalse(rejected.longerOmitted());
    }

    @Test
    void unconfirmedContinuationRemainsUnknownAndNoHiddenChangesAffectResults() {
        var world = world(false);
        var game = Orders.start(world);
        var position = StrikeSeriesTest.model(game);
        var result = generate(position, 0, 2, 0, 8);
        var id = game.world().troops().stackAt(FIRST).orElseThrow().members().getFirst();
        var changed = game.world().withRemainingMovement(id, 0).economy().credit(Side.RED, 900);
        var updated = game.pickups().afterEvent(Side.RED, changed, List.of());
        assertEquals(result, generate(StrikeSeriesTest.model(updated), 0, 2, 0, 8));
        // Дальняя группа не подтверждена на ветви, но её не отождествляем с гибелью/захватом.
        assertTrue(search(result, Orders.ENEMY).count(StrikeStatus.UNKNOWN).signum() > 0);
    }

    private static void checkMass(PresumedPosition position, SeriesAction action) {
        var direct = SeriesPass.INSTANCE.analyze(new SeriesQuery(position, action.target(), action.waves(), Set.of()))
                .orElseThrow();
        StrikeSeriesTest.assertMass(direct);
        var evaluated = (ActionEvaluation.Available) action.evaluate(ActionContext.start(position));
        assertEquals(direct.proposal(), evaluated.proposal());
        assertEquals(0, BigDecimal.ONE.compareTo(evaluated.branches().stream().map(branch -> branch.probability())
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private static WorldState world(boolean reverse) {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, reverse ? SECOND : FIRST);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, reverse ? FIRST : SECOND);
        var far = b.state().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var defender = far.state().troops().add(TYPES.spearman(), Side.BLUE, Orders.ENEMY);
        return defender.state().troops().add(TYPES.spearman(), Side.BLUE, FIELD).state();
    }

    private static OffenseResult generate(PresumedPosition position, int singles, int requiredSingles,
                                          int series, int requiredSeries) {
        return OffensePass.INSTANCE.analyze(new OffenseQuery(position, new OffensiveBudget(singles, requiredSingles),
                new OffensiveBudget(series, requiredSeries)));
    }

    private static TargetSeries search(OffenseResult result, Cell target) {
        return result.series().stream().filter(item -> item.target().cell().equals(target)).findFirst().orElseThrow();
    }
}
