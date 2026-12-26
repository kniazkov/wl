package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Общая квота нескольких структурных целей и объединение физически равных описаний. */
final class PeacefulSearchTest {
    private static final Cell HOME = new Cell(3, 3);
    private static final Cell ENEMY = new Cell(28, 28);
    private static final Cell FIELD = new Cell(10, 10);
    private static final Cell FIRST = new Cell(9, 10);
    private static final Cell SECOND = new Cell(11, 11);

    @Test
    void schedulerDoesNotSpendOneMandatoryTargetsQuotaOnAnother() {
        var position = position();
        var group = group(position);
        var a = target(FIRST, Set.of(PeacefulReason.MARCH));
        var b = target(SECOND, Set.of(PeacefulReason.MARCH));
        // Искусственный каталог проверяет общий планировщик квот, не выдаёт два последних замка.
        var stack = new PeacefulStack(FIELD, List.of(group), 4, List.of(a, b), 3);
        var catalog = new PeacefulCatalog(List.of(stack), Set.of(FIRST, SECOND));
        var report = PeacefulPass.search(ActionContext.start(position), catalog, List.of(), new PeacefulBudget(0, 1));
        assertEquals(2, report.targets().size());
        assertTrue(report.targets().stream().allMatch(item -> item.attempts().size() == 1));
        assertTrue(report.targets().stream().allMatch(item -> item.count(PeacefulSearchStatus.OMITTED)
                .equals(BigInteger.valueOf(4))));
        assertEquals(BigInteger.valueOf(15), report.omittedUnlistedTargets());
        assertEquals(BigInteger.valueOf(23), report.omitted());
        assertTrue(report.proposals().stream().allMatch(item -> item.requiredTargets().isEmpty()));
    }

    @Test
    void canonicalMergePreservesReasonsAndProvesEqualBranchesWithoutDuplicatingPhysicalAction() {
        var position = position();
        var context = ActionContext.start(position);
        var group = group(position);
        var a = new PeacefulAction(group, SECOND, Set.of(PeacefulReason.MARCH), List.of());
        var b = new PeacefulAction(group, SECOND, Set.of(PeacefulReason.ADVANCE), List.of());
        var first = a.detailed(context);
        var second = b.detailed(context);
        var canonical = new PeacefulCanonical();
        canonical.add(new PeacefulAttempt(a, first));
        canonical.add(new PeacefulAttempt(b, second));
        var answers = canonical.answers();
        assertEquals(1, answers.size());
        var item = answers.getFirst();
        assertEquals(Set.of(PeacefulReason.MARCH, PeacefulReason.ADVANCE), item.reasons());
        assertEquals(2, item.equivalents().size());
        var reversed = new PeacefulCanonical();
        reversed.add(new PeacefulAttempt(b, second));
        reversed.add(new PeacefulAttempt(a, first));
        assertEquals(answers, reversed.answers());
        assertEquals(item.proposal(), ((com.kniazkov.war.ai.composition.ActionEvaluation.Available)
                item.representative().evaluate(context)).proposal());
    }

    @Test
    void reservedGroupIsExplicitlyImpossibleAndConsumesOneAttempt() {
        var position = position();
        var context = new ActionContext(position, ActionContext.start(position).budget(), group(position).members());
        var stack = new PeacefulStack(FIELD, List.of(group(position)), 0,
                List.of(target(FIRST, Set.of(PeacefulReason.MARCH))), 0);
        var catalog = new PeacefulCatalog(List.of(stack), Set.of(FIRST));
        var report = PeacefulPass.search(context, catalog, List.of(), new PeacefulBudget(0, 1));
        assertEquals(BigInteger.ONE, report.targets().getFirst().count(PeacefulSearchStatus.IMPOSSIBLE));
        assertEquals(BigInteger.ZERO, report.omitted());
        assertTrue(report.proposals().isEmpty());
    }

    private static PeacefulTarget target(Cell cell, Set<PeacefulReason> reasons) {
        return new PeacefulTarget(cell, reasons, true, PeacefulTarget.Threat.NONE);
    }

    private static OffensiveGroup group(PresumedPosition position) {
        Set<FighterRef> refs = position.roster().stack(FIELD).stream().map(item -> item.reference())
                .collect(Collectors.toUnmodifiableSet());
        return new OffensiveGroup(FIELD, refs);
    }

    private static PresumedPosition position() {
        var type = UnitCatalog.V1.spearman();
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY));
        var spec = new CastleSpec(35, List.of(type));
        var world = new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.RED),
                ENEMY, CastleState.starting(spec, Side.BLUE)));
        var fighter = world.troops().add(type, Side.RED, FIELD);
        var game = GameState.start(fighter.state(), Side.RED, 17);
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)), Side.RED);
    }
}
