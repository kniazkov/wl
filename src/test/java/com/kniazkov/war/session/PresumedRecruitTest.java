package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionBranch;
import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.composition.CashEffect;
import com.kniazkov.war.ai.composition.CompositionPass;
import com.kniazkov.war.ai.composition.CompositionQuery;
import com.kniazkov.war.ai.composition.ResponseAction;
import com.kniazkov.war.ai.move.MoveAction;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.PresumedStrengthPass;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.projection.RecruitPlacement;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseStep;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strength.FighterRef.Arrival;
import com.kniazkov.war.ai.strength.FighterRef.Recruited;
import com.kniazkov.war.ai.strike.MaterialChanges;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.engine.state.WorldSnapshot;
import com.kniazkov.war.engine.state.WorldState;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Локальные пополнения P14: общее происхождение, отдельные ветви, отсутствие новых номеров партии. */
final class PresumedRecruitTest {
    private static final Cell FIRST = new Cell(10, 10);
    private static final Cell SECOND = new Cell(11, 10);
    private static final Cell TARGET = new Cell(12, 10);

    @Test
    void identitiesAreTypedOrderedAndCanonicalWithoutLocalAdapterNumbers() {
        var own = new FighterRef.Own(new UnitId(1));
        var seen = new FighterRef.Visible(FIRST, 0, TYPES.spearman());
        var a = ref(FIRST, 0, 0);
        var b = ref(FIRST, 0, 1);
        var c = ref(FIRST, 1, 0);
        var d = ref(SECOND, 0, 0);
        var ordered = List.of(own, seen, a, b, c, d);
        assertEquals(ordered, List.of(d, c, b, seen, own, a).stream().sorted(FighterRef.ORDER).toList());
        assertEquals(6, ordered.stream().map(FighterRef::canonicalKey).distinct().count());
        assertEquals("own:1", own.canonicalKey());
        assertEquals("visible:10,10:0:" + TYPES.spearman().code(), seen.canonicalKey());
        assertTrue(a.canonicalKey().startsWith("recruited:10,10:RUINS_REWARD:0:0:"));
        assertThrows(IllegalArgumentException.class, () -> ref(FIRST, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> ref(FIRST, 0, -1));
    }

    @Test
    void sourcesAndRepeatedActionsKeepCommonPrefixAndNeverReuseDeadSlot() {
        var root = model();
        var a = ref(FIRST, 0, 0);
        var b = ref(FIRST, 0, 1);
        var c = ref(FIRST, 1, 0);
        var d = ref(SECOND, 0, 0);
        var prefix = add(root, a, b);
        var left = add(prefix, c);
        var right = add(prefix, d);
        assertEquals(left.roster().local(a), right.roster().local(a));
        assertEquals(prefix.roster().local(b), right.roster().local(b));
        assertEquals(prefix, add(root, a, b));
        assertTrue(root.roster().local(a).isEmpty());
        assertTrue(left.roster().local(d).isEmpty());
        assertTrue(right.roster().local(c).isEmpty());
        var dead = remove(left, a);
        assertEquals(left.roster().local(a), dead.roster().local(a));
        assertTrue(dead.roster().fighter(a).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> add(dead, a));
        assertThrows(IllegalArgumentException.class, () -> add(root, a, a));
        var added = add(dead, d);
        assertTrue(added.roster().local(d).orElseThrow().compareTo(left.roster().local(c).orElseThrow()) > 0);
        assertTrue(added.roster().fighter(b).isPresent());
        assertTrue(prefix.roster().fighter(a).isPresent());
    }

    @Test
    void alternativeTypesDoNotShareIdentityOrUseSameSlotInOneBranch() {
        var root = model();
        var a = ref(FIRST, 0, 0);
        var alternative = new Recruited(FIRST, Arrival.RUINS_REWARD, 0, 0, TYPES.dragon());
        assertNotEquals(a, alternative);
        assertNotEquals(0, FighterRef.ORDER.compare(a, alternative));
        assertNotEquals(a.canonicalKey(), alternative.canonicalKey());
        var left = add(root, a);
        var right = add(root, alternative);
        assertTrue(left.roster().fighter(alternative).isEmpty());
        assertTrue(right.roster().fighter(a).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> add(root, a, alternative));
        assertThrows(IllegalArgumentException.class, () -> add(remove(left, a), alternative));
        assertThrows(IllegalArgumentException.class, () -> add(root, ref(new Cell(-1, 0), 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> add(root, ref(new Cell(4, 3), 0, 0)));
    }

    @Test
    void conditionalRecruitsHaveFullPointsAndRealMoveMatchesWithoutNewGameIdentity() {
        var original = Orders.world().troops().add(TYPES.knight(), Side.RED, FIRST);
        var game = Orders.start(original.state());
        var before = game.snapshot();
        var root = StrikeSeriesTest.model(game);
        var a = ref(FIRST, 0, 0);
        var position = add(root, a);
        var joined = position.roster().fighter(a).orElseThrow();
        assertEquals(TYPES.spearman().movement(), joined.model().remainingMovement());
        assertEquals(Side.RED, joined.model().owner());
        assertEquals(FighterKnowledge.UNKNOWN, joined.knowledge());
        assertTrue(position.inspection().ownUnit(joined.model().id()).isPresent());
        var move = new MoveAction(SECOND, Set.of(a));
        var result = (ActionEvaluation.Available) move.evaluate(ActionContext.start(position));
        var after = result.branches().getFirst().position();
        assertEquals(joined.model().id(), after.roster().local(a).orElseThrow());
        assertTrue(result.proposal().key().contains(a.canonicalKey()));
        var actualNew = original.state().troops().add(TYPES.spearman(), Side.RED, FIRST);
        var actual = Orders.apply(Orders.start(actualNew.state()), Orders.to(SECOND, actualNew.id()));
        assertEquals(actual.world().troops().location(actualNew.id()).orElseThrow(),
                after.roster().fighter(a).orElseThrow().cell());
        assertEquals(actual.world().unit(actualNew.id()).orElseThrow().remainingMovement(),
                after.roster().fighter(a).orElseThrow().model().remainingMovement());
        assertEquals(before, game.snapshot());
        assertTrue(PresumedStrengthPass.INSTANCE.analyze(after).army().orElseThrow().overall()
                .contributions().containsKey(a));
    }

    @Test
    void compositionReevaluatesNewFighterAndPreventsDoubleReservationAndResurrection() {
        var root = model();
        var a = ref(FIRST, 0, 0);
        var start = ActionContext.start(root);
        var move = new MoveAction(SECOND, Set.of(a));
        var add = recruitAction(a);
        assertTrue(move.evaluate(start) instanceof ActionEvaluation.Rejected);
        var query = new CompositionQuery(start, List.of(add, move));
        var result = CompositionPass.INSTANCE.analyze(query);
        assertEquals(ActionStatus.AVAILABLE, result.status());
        var after = result.branches().getFirst().context();
        assertEquals(SECOND, after.position().roster().fighter(a).orElseThrow().cell());
        assertEquals(Set.of(a), after.reserved());
        assertEquals(result, CompositionPass.INSTANCE.analyze(query));
        var conflict = CompositionPass.INSTANCE.analyze(new CompositionQuery(start,
                List.of(add, move, new MoveAction(TARGET, Set.of(a)))));
        assertEquals(ActionStatus.IMPOSSIBLE, conflict.status());
        var dead = remove(after.position(), a);
        var former = after.position().roster().fighter(a).orElseThrow().model();
        assertThrows(IllegalArgumentException.class, () -> dead.advance(ProjectionDelta.movement(
                List.of(new PlacedFighter(former, SECOND)))));
        var fake = new ActionBranch(after.position(), BigDecimal.ONE, Set.of(), CashEffect.NONE);
        assertEquals(ActionStatus.IMPOSSIBLE, ActionContext.start(dead).check(fake));
    }

    @Test
    void compositionConditionsRetainDeadLocalProvenance() {
        var root = model();
        var dead = remove(add(root, ref(FIRST, 0, 0)), ref(FIRST, 0, 0));
        var recruit = ref(SECOND, 0, 0);
        var actions = List.of(recruitAction(recruit), new MoveAction(TARGET, Set.of(recruit)));
        var a = CompositionPass.INSTANCE.analyze(new CompositionQuery(ActionContext.start(root), actions));
        var b = CompositionPass.INSTANCE.analyze(new CompositionQuery(ActionContext.start(dead), actions));
        assertEquals(ActionStatus.AVAILABLE, a.status());
        assertEquals(ActionStatus.AVAILABLE, b.status());
        assertNotEquals(a.proposal().orElseThrow().key(), b.proposal().orElseThrow().key());
        assertEquals(a.proposal().orElseThrow().evaluation(), b.proposal().orElseThrow().evaluation());
        assertFalse(b.branches().getFirst().context().position().roster().fighter(ref(FIRST, 0, 0)).isPresent());
    }

    @Test
    void hiddenActualCounterDoesNotInfluenceLocalAllocationAndCapacityStillApplies() {
        var game = Orders.start(Orders.world());
        var data = game.world().snapshot();
        var altered = new WorldSnapshot(data.rules(), new UnitId(12345), data.ruins(), data.units(),
                data.deployment(), data.orders(), data.libraryAccess(), data.bags(), data.economies());
        var other = Orders.start(WorldState.restore(game.world().map(), altered));
        var a = ref(FIRST, 0, 0);
        var root = StrikeSeriesTest.model(game);
        var expected = add(root, a);
        assertEquals(expected, add(StrikeSeriesTest.model(other), a));
        assertNotEquals(other.world().snapshot().nextUnitId(), expected.roster().local(a).orElseThrow());
        var tooMany = java.util.stream.IntStream.range(0, 9).mapToObj(index -> ref(FIRST, 0, index))
                .toArray(Recruited[]::new);
        assertThrows(IllegalArgumentException.class, () -> add(root, tooMany));
        assertTrue(root.roster().fighter(a).isEmpty());
        assertEquals(data, game.world().snapshot());
    }

    private static ResponseAction recruitAction(Recruited ref) {
        return context -> {
            var before = context.position();
            var after = add(before, ref);
            var step = new ResponseStep(ResponseStep.Kind.EXPLORE, Optional.empty(), ref.source(), Set.of(),
                    ref.canonicalKey());
            var value = new ResponseOutcome(BigDecimal.ONE, MaterialChanges.between(before, after),
                    ResponseOutcome.End.CONTINUES);
            var proposal = new ResponseProposal(ref.canonicalKey(), new ResponsePlan(List.of(step)),
                    new ResponseEvaluation.Outcomes(List.of(value)), Set.of(), Set.of());
            return new ActionEvaluation.Available(proposal, List.of(
                    new ActionBranch(after, BigDecimal.ONE, Set.of(), CashEffect.NONE)));
        };
    }

    private static PresumedPosition model() {
        return StrikeSeriesTest.model(Orders.start(Orders.world()));
    }

    private static Recruited ref(Cell source, int occurrence, int ordinal) {
        return new Recruited(source, Arrival.RUINS_REWARD, occurrence, ordinal, TYPES.spearman());
    }

    private static PresumedPosition add(PresumedPosition position, Recruited... refs) {
        var recruits = List.of(refs).stream().map(ref -> new RecruitPlacement(ref, ref.source())).toList();
        return position.advance(new ProjectionDelta(List.of(), Set.of(), Map.of(), Set.of(), Set.of(), Set.of(),
                recruits));
    }

    private static PresumedPosition remove(PresumedPosition position, Recruited ref) {
        return position.advance(new ProjectionDelta(List.of(), Set.of(position.roster().local(ref).orElseThrow()),
                Map.of(), Set.of(), Set.of(), Set.of()));
    }
}
