package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.CompositeBranch;
import com.kniazkov.war.ai.composition.CompositionPass;
import com.kniazkov.war.ai.composition.CompositionQuery;
import com.kniazkov.war.ai.composition.SeriesAction;
import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.StrikeSeriesTest.model;
import static com.kniazkov.war.session.StrikeSeriesTest.refs;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P14.3: реальные независимые удары по двум городам и общие ограничения ресурсов. */
final class CompositionTest {
    private static final Cell OTHER = new Cell(13, 10);
    private static final Cell FIRST = new Cell(27, 28);
    private static final Cell SECOND = new Cell(12, 10);

    @Test
    void twoCitiesUseConditionalPositionsAndBothRealCommands() {
        var first = twoCastles().troops().add(TYPES.spearman(), Side.RED, FIRST);
        var second = first.state().troops().add(TYPES.cavalry(), Side.RED, SECOND);
        var defender = second.state().troops().add(TYPES.spearman(), Side.BLUE, Orders.ENEMY);
        var game = Orders.start(defender.state());
        var before = model(game);
        var a = new StrikeAction(Orders.ENEMY, refs(before, FIRST));
        var b = new StrikeAction(OTHER, refs(before, SECOND));
        var query = new CompositionQuery(ActionContext.start(before), List.of(a, b));
        var result = CompositionPass.INSTANCE.analyze(query);
        assertEquals(ActionStatus.AVAILABLE, result.status());
        assertEquals(2, result.branches().size());
        assertEquals(Set.of(Orders.ENEMY, OTHER), result.proposal().orElseThrow().requiredTargets());
        assertEquals(2, result.proposal().orElseThrow().plan().steps().size());
        for (var branch : result.branches()) {
            var intermediate = branch.executed().getFirst().after();
            var repeated = (ActionEvaluation.Available) b.evaluate(intermediate);
            assertEquals(repeated.branches().getFirst().position(), branch.context().position());
            assertEquals(Side.RED, branch.context().position().ownerAt(OTHER).orElseThrow());
            assertEquals(2, branch.context().reserved().size());
        }
        var firstAttack = Orders.apply(game, Orders.to(Orders.ENEMY, first.id()));
        var actual = Orders.apply(firstAttack, Orders.to(OTHER, second.id()));
        var expected = result.branches().stream().filter(branch -> branch.context().position().ownerAt(Orders.ENEMY)
                .orElseThrow() == actual.world().castles().at(Orders.ENEMY).owner()).findFirst().orElseThrow();
        assertEquals(actual.world().unit(first.id()).isPresent(),
                expected.context().position().roster().fighter(refs(before, FIRST).iterator().next()).isPresent());
        assertEquals(actual.world().unit(second.id()).orElseThrow().remainingMovement(),
                expected.context().position().roster().stack(OTHER).getFirst().model().remainingMovement());
        assertEquals(result, CompositionPass.INSTANCE.analyze(query));
        assertEquals(before, model(game));
        assertMass(result.branches());
    }

    @Test
    void sameKnightOrStationaryCarrierCannotBeAssignedToBothShores() {
        var source = new Cell(11, 11);
        var firstTarget = new Cell(12, 12);
        var secondTarget = new Cell(10, 9);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, firstTarget))
                .place(new MapObject(MapObject.Type.CASTLE, secondTarget)).terrain(source, Terrain.WATER).build();
        var towns = new HashMap<>(Orders.castles());
        var neutral = CastleState.neutral(new CastleSpec(35, List.of(TYPES.spearman())), 1);
        towns.put(firstTarget, neutral);
        towns.put(secondTarget, neutral);
        var ship = new WorldState(map, towns).troops().add(TYPES.ship(), Side.RED, source);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, source);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, source);
        var game = Orders.start(foot.state());
        var before = model(game);
        var hero = before.roster().stack(source).stream().filter(item -> item.model().type().canCarryBonuses())
                .findFirst().orElseThrow().reference();
        var passenger = before.roster().stack(source).stream().filter(item -> item.model().type() == TYPES.spearman())
                .findFirst().orElseThrow().reference();
        var a = new StrikeAction(firstTarget, Set.of(hero));
        var b = new StrikeAction(secondTarget, Set.of(hero));
        var c = new StrikeAction(secondTarget, Set.of(passenger));
        var initial = ActionContext.start(before);
        assertTrue(a.evaluate(initial) instanceof ActionEvaluation.Available);
        assertTrue(b.evaluate(initial) instanceof ActionEvaluation.Available);
        assertTrue(c.evaluate(initial) instanceof ActionEvaluation.Available);
        for (var other : List.of(b, c)) {
            var failed = CompositionPass.INSTANCE.analyze(new CompositionQuery(initial, List.of(a, other)));
            assertEquals(ActionStatus.IMPOSSIBLE, failed.status());
            assertTrue(failed.proposal().isEmpty());
            assertEquals(1, failed.branches().getFirst().executed().size());
        }
        var actual = Orders.apply(game, Orders.to(firstTarget, knight.id()));
        assertEquals(Side.RED, actual.world().castles().at(firstTarget).owner());
        assertEquals(source, actual.world().troops().location(ship.id()).orElseThrow());
    }

    @Test
    void seriesOnlyReservesActuallyUsedWavesOnEachBranchAndStopsAfterVictory() {
        var spare = new Cell(28, 27);
        var first = twoCastles().troops().add(TYPES.spearman(), Side.RED, FIRST);
        var second = first.state().troops().add(TYPES.spearman(), Side.RED, spare);
        var defender = second.state().troops().add(TYPES.spearman(), Side.BLUE, Orders.ENEMY);
        var before = model(Orders.start(defender.state()));
        var action = new SeriesAction(Orders.ENEMY, List.of(refs(before, FIRST), refs(before, spare)));
        var result = (ActionEvaluation.Available) action.evaluate(ActionContext.start(before));
        var early = result.branches().stream().filter(branch -> branch.position().ownerAt(Orders.ENEMY)
                .orElseThrow() == Side.RED && branch.reserved().size() == 1).findFirst().orElseThrow();
        var waiting = refs(before, spare).iterator().next();
        assertFalse(early.reserved().contains(waiting));
        assertEquals(TYPES.spearman().movement(), early.position().roster().fighter(waiting)
                .orElseThrow().model().remainingMovement());
        assertTrue(result.branches().stream().anyMatch(branch -> branch.reserved().contains(waiting)));
    }

    @Test
    void anEndedGameDoesNotPayForOrExecuteAFurtherAction() {
        var first = Orders.world().troops().add(TYPES.cavalry(), Side.RED, FIRST);
        var spare = first.state().troops().add(TYPES.spearman(), Side.RED, SECOND);
        var before = model(Orders.start(spare.state()));
        var a = new StrikeAction(Orders.ENEMY, refs(before, FIRST));
        var result = CompositionPass.INSTANCE.analyze(new CompositionQuery(ActionContext.start(before),
                List.of(a, context -> {
                    throw new AssertionError("После победы действие не вызывается");
                })));
        assertEquals(ActionStatus.IMPOSSIBLE, result.status());
        assertEquals(CompositeBranch.Stop.TERMINAL, result.branches().getFirst().stop());
        assertEquals(1, result.branches().getFirst().executed().size());
        assertEquals(1, result.branches().getFirst().context().reserved().size());
    }

    private static WorldState twoCastles() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, OTHER)).build();
        var towns = new HashMap<>(Orders.castles());
        towns.put(OTHER, CastleState.starting(new CastleSpec(35, List.of(TYPES.spearman())), Side.BLUE));
        return new WorldState(map, towns);
    }

    private static void assertMass(List<CompositeBranch> branches) {
        assertEquals(0, BigDecimal.ONE.compareTo(branches.stream().map(CompositeBranch::probability)
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }
}
