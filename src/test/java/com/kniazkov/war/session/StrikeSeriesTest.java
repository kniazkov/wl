package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.response.InitialResponsePass;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseQuery;
import com.kniazkov.war.ai.series.SeriesNode;
import com.kniazkov.war.ai.series.SeriesPass;
import com.kniazkov.war.ai.series.SeriesQuery;
import com.kniazkov.war.ai.series.StrikeSeries;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Серия условных боёв: вероятности и продолжения проверены реальными приказами. */
final class StrikeSeriesTest {
    private static final Cell FIRST = new Cell(27, 28);
    private static final Cell SECOND = new Cell(28, 27);

    @Test
    void firstOrSecondCaptureLeavesUnusedPointsAndMatchesRealCommands() {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIRST);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, SECOND);
        var defender = b.state().troops().add(TYPES.spearman(), Side.BLUE, Orders.ENEMY);
        var game = Orders.start(defender.state());
        var before = model(game);
        var result = series(before, Orders.ENEMY, FIRST, SECOND);
        var initialWin = result.root().edges().stream().filter(edge -> edge.outcome().battle().victory())
                .findFirst().orElseThrow();
        var initialLoss = result.root().edges().stream().filter(edge -> !edge.outcome().battle().victory())
                .findFirst().orElseThrow();
        assertEquals(SeriesNode.StopReason.CAPTURED, ((SeriesNode.Stop) initialWin.next()).reason());
        var waiting = refs(before, SECOND).iterator().next();
        assertEquals(TYPES.spearman().movement(),
                initialWin.outcome().position().roster().fighter(waiting).orElseThrow().model().remainingMovement());
        var next = (SeriesNode.Attack) initialLoss.next();
        assertEquals(initialLoss.outcome().position(), next.strike().approach().position());
        var firstRef = refs(before, FIRST).iterator().next();
        assertTrue(next.strike().approach().position().roster().fighter(firstRef).isEmpty());
        var p = initialWin.outcome().value().probability();
        var twice = p.add(BigDecimal.ONE.subtract(p).multiply(p));
        assertEquals(0, twice.compareTo(winMass(result)));
        assertMass(result);
        verifyRealOutcomes(defender.state(), a.id(), b.id(), defender.id(), before, result);
        assertEquals(before, model(game));
        assertEquals(result, series(before, Orders.ENEMY, FIRST, SECOND));
        assertNotEquals(result.proposal().plan(), series(before, Orders.ENEMY, SECOND, FIRST).proposal().plan());
        // Повтор уже погибшего отряда не является новой альтернативой модели.
        assertEquals(result.proposal(), series(before, Orders.ENEMY, FIRST, SECOND, SECOND).proposal());
    }

    @Test
    void fieldSeriesMergesEqualTerminalPositionsAndKeepsAllProbability() {
        var target = new Cell(11, 10);
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, new Cell(11, 9));
        var firstDefender = b.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var secondDefender = firstDefender.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var before = model(Orders.start(secondDefender.state()));
        var result = series(before, target, Orders.FIELD, new Cell(11, 9));
        assertMass(result);
        // Разные первые потери могут дать одну и ту же конечную расстановку ровно с одним защитником.
        var paths = result.root().edges().stream().mapToInt(edge -> edge.next() instanceof SeriesNode.Attack attack
                ? attack.edges().size() : 1).sum();
        assertTrue(result.outcomes().size() < paths);
        assertEquals(result.outcomes().size(),
                result.outcomes().stream().map(item -> item.position()).distinct().count());
        var plan = result.proposal().plan();
        assertEquals(target, plan.target().orElseThrow());
        assertEquals(1, plan.steps().size());
        var baseline = new ResponseProposal("wait", ResponsePlan.NONE, new ResponseEvaluation.Outcomes(
                List.of(new ResponseOutcome(BigDecimal.ONE, Map.of(), ResponseOutcome.End.CONTINUES))),
                Set.of(), Set.of());
        var forecast = InitialResponsePass.INSTANCE.analyze(new ResponseQuery(Side.RED, 50, before.active(),
                List.of(baseline, result.proposal(), result.proposal()), ResponseQuery.Mode.COMPLETE));
        assertEquals(2, forecast.options().size());
        assertEquals(1, forecast.depth());
    }

    @Test
    void hiddenMovementsBonusesAndInstructionsDoNotChangeTheOneLevelResult() {
        var a = Orders.world().troops().add(TYPES.knight(), Side.RED, FIRST);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, SECOND);
        var defender = b.state().troops().add(TYPES.knight(), Side.BLUE, Orders.ENEMY);
        var game = Orders.start(defender.state());
        var before = model(game);
        var original = series(before, Orders.ENEMY, FIRST, SECOND);
        var changed = game.world().withBonuses(a.id(), List.of(Bonus.COMMAND_4, Bonus.INVULNERABILITY))
                .withBonuses(defender.id(), List.of(Bonus.INVULNERABILITY)).withRemainingMovement(b.id(), 0)
                .castles().order(Side.RED, Orders.HOME, TYPES.spearman())
                .troops().assign(Side.RED, Set.of(b.id()), List.of(new Cell(28, 26)));
        var updated = game.pickups().afterEvent(Side.RED, changed, List.of());
        assertEquals(original, series(model(updated), Orders.ENEMY, FIRST, SECOND));
        assertTrue(original.proposal().requiredTargets().contains(Orders.ENEMY));
    }

    private static void verifyRealOutcomes(WorldState world, UnitId first, UnitId second, UnitId defender,
                                           PresumedPosition model, StrikeSeries plan) {
        boolean firstWon = false;
        boolean secondWon = false;
        for (int seed = 1; seed <= 64 && !(firstWon && secondWon); seed++) {
            var funded = world.economy().credit(Side.RED, 2000).economy().credit(Side.BLUE, 2000);
            var game = Orders.advance(GameState.start(funded, Side.RED, seed));
            var after = Orders.apply(game, Orders.to(Orders.ENEMY, first));
            if (after.world().castles().at(Orders.ENEMY).owner() == Side.RED) {
                firstWon = true;
            } else {
                after = Orders.apply(after, Orders.to(Orders.ENEMY, second));
                secondWon |= after.world().castles().at(Orders.ENEMY).owner() == Side.RED;
            }
            var actual = after;
            assertTrue(plan.outcomes().stream().anyMatch(outcome -> matches(actual, outcome.position(),
                    Map.of(refs(model, FIRST).iterator().next(), first, refs(model, SECOND).iterator().next(), second,
                            new FighterRef.Own(defender), defender))));
        }
        assertTrue(firstWon);
        assertTrue(secondWon);
    }

    private static boolean matches(GameState actual, PresumedPosition position, Map<FighterRef, UnitId> ids) {
        return position.ownerAt(Orders.ENEMY).orElseThrow() == actual.world().castles().at(Orders.ENEMY).owner()
                && ids.entrySet().stream().allMatch(entry -> {
                    var model = position.roster().fighter(entry.getKey());
                    var real = actual.world().unit(entry.getValue());
                    return model.isEmpty() == real.isEmpty() && (model.isEmpty()
                            || model.orElseThrow().cell().equals(actual.world().troops()
                            .location(entry.getValue()).orElseThrow())
                            && model.orElseThrow().model().remainingMovement()
                            == real.orElseThrow().remainingMovement());
                });
    }

    static PresumedPosition model(GameState game) {
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)), Side.RED);
    }

    static Set<FighterRef> refs(PresumedPosition position, Cell site) {
        return position.roster().stack(site).stream().map(fighter -> fighter.reference())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    static StrikeSeries series(PresumedPosition position, Cell target, Cell... origins) {
        var waves = java.util.Arrays.stream(origins).map(cell -> refs(position, cell)).toList();
        return SeriesPass.INSTANCE.analyze(new SeriesQuery(position, target, waves, Set.of())).orElseThrow();
    }

    static BigDecimal winMass(StrikeSeries series) {
        var target = series.proposal().plan().target().orElseThrow();
        return series.outcomes().stream().filter(outcome -> !outcome.position().board()
                .hostile(target, outcome.position().actor())).map(item -> item.value().probability())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static void assertMass(StrikeSeries series) {
        assertEquals(0, BigDecimal.ONE.compareTo(series.outcomes().stream().map(item -> item.value().probability())
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
        assertFalse(series.outcomes().isEmpty());
    }
}
