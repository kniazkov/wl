package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.assets.AssetValue;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.ai.response.HabitResponsePass;
import com.kniazkov.war.ai.response.HabitResponseQuery;
import com.kniazkov.war.ai.response.InitialResponsePass;
import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseOutcome;
import com.kniazkov.war.ai.response.ResponsePlan;
import com.kniazkov.war.ai.response.ResponseProposal;
import com.kniazkov.war.ai.response.ResponseQuery;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.ai.strike.MaterialChanges;
import com.kniazkov.war.ai.strike.SingleStrike;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.session.position.SessionPosition;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Непосредственные ветви одиночного удара сопоставлены с P10, P12, P02 и настоящими командами. */
final class SingleStrikeTest {
    @Test
    void fieldBattleHasBothExactBranchesAndRealOutcomeWithCorrectPoints() {
        var target = new Cell(11, 10);
        var attacker = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var defender = attacker.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var game = Orders.start(defender.state());
        var before = model(game);
        var own = refs(before, Orders.FIELD).iterator().next();
        var enemy = new FighterRef.Own(defender.id());
        var result = strike(before, Orders.FIELD, target);
        assertEquals(2, result.branches().size());
        assertP10(result);
        for (var branch : result.branches()) {
            var won = branch.battle().victory();
            assertEquals(Set.of(won ? enemy : own), branch.lost());
            assertEquals(won ? Map.of(Side.BLUE, -3.0) : Map.of(Side.RED, -3.0), branch.value().changes());
            assertEquals(ResponseOutcome.End.CONTINUES, branch.value().end());
            var survivor = branch.position().roster().fighter(won ? own : enemy).orElseThrow();
            assertEquals(FighterKnowledge.UNKNOWN, survivor.knowledge());
            assertEquals(won ? TYPES.spearman().movement() - 2 : TYPES.spearman().movement(),
                    survivor.model().remainingMovement());
        }
        var actual = Orders.apply(game, Orders.to(target, attacker.id()));
        var matching = result.branches().stream().filter(branch -> branch.battle().victory()
                == actual.world().unit(attacker.id()).isPresent()).findFirst().orElseThrow();
        assertEquals(actual.world().unit(defender.id()).isPresent(),
                matching.position().roster().fighter(enemy).isPresent());
        assertEquals(before, model(game));
    }

    @Test
    void lastCastleAfterApproachCountsDestroyedWallAndRemoteEliminationExactlyOnce() {
        var origin = new Cell(25, 25);
        var force = Orders.world().troops().add(TYPES.griffin(), Side.RED, origin);
        var remote = force.state().troops().add(TYPES.knight(), Side.BLUE, new Cell(31, 31));
        var game = Orders.start(remote.state());
        var before = model(game);
        var result = strike(before, origin, Orders.ENEMY);
        assertP10(result);
        var branch = result.branches().getFirst();
        var ref = refs(before, origin).iterator().next();
        assertEquals(BigDecimal.ONE, branch.value().probability());
        assertEquals(Set.of(new FighterRef.Own(remote.id())), branch.lost());
        var p12 = SideStrengthPass.INSTANCE.analyze(graph(game)).score(Side.BLUE);
        var afterCastle = AssetValue.castle(35, 0, before.castles().get(Orders.ENEMY).products());
        assertEquals(afterCastle, branch.value().change(Side.RED), 1e-12);
        assertEquals(-p12.castles() - TYPES.knight().strength() - p12.knights(),
                branch.value().change(Side.BLUE), 1e-12);
        assertEquals(ResponseOutcome.End.WINS, branch.value().end());
        assertEquals(Set.of(Orders.ENEMY), result.proposal().requiredTargets());
        assertEquals(0, branch.position().castles().get(Orders.ENEMY).walls());
        assertTrue(branch.position().castles().get(Orders.ENEMY).order().orElseThrow().isEmpty());
        var waiting = Orders.apply(game, Orders.to(Orders.ENEMY, force.id()));
        var actual = Orders.apply(waiting, Go.INSTANCE);
        assertEquals(actual.world().unit(force.id()).orElseThrow().remainingMovement(),
                branch.position().roster().fighter(ref).orElseThrow().model().remainingMovement());
        assertEquals(actual.world().castles().at(Orders.ENEMY).owner(),
                branch.position().ownerAt(Orders.ENEMY).orElseThrow());
        assertTrue(actual.world().unit(remote.id()).isEmpty());
        assertTrue(MaterialChanges.between(before, result.approach().position()).isEmpty());
        assertEquals(before, model(game));
    }

    @Test
    void neutralCastleGivesOnlyItsNewValueAndRealP02EventSupportsTheNextAssault() {
        var neutral = new Cell(13, 10);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, neutral)).build();
        var castles = new HashMap<>(Orders.castles());
        castles.put(neutral, CastleState.neutral(new CastleSpec(35, List.of(TYPES.spearman())), 3));
        var force = new WorldState(map, castles).troops().add(TYPES.cavalry(), Side.RED, new Cell(12, 10));
        var reserve = force.state().troops().add(TYPES.griffin(), Side.RED, new Cell(27, 28));
        var game = Orders.start(reserve.state());
        var result = strike(model(game), new Cell(12, 10), neutral);
        var branch = result.branches().getFirst();
        assertEquals(Map.of(Side.RED, 11.0), branch.value().changes());
        assertEquals(ResponseOutcome.End.CONTINUES, branch.value().end());
        assertTrue(result.proposal().requiredTargets().isEmpty());
        assertEquals(Set.of(new HabitPattern(HabitAction.ASSAULT, HabitContext.CASTLE)), result.proposal().habits());
        var captured = Orders.apply(game, Orders.to(neutral, force.id()));
        assertEquals(captured.world().castles().at(neutral).fortification(),
                branch.position().castles().get(neutral).walls());
        verifyHabit(captured, strike(model(captured), new Cell(27, 28), Orders.ENEMY));
    }

    @Test
    void impossibleAndHiddenDifferentInputsDoNotInventAnAttackOrAlterCanonicalPlan() {
        var target = new Cell(11, 10);
        var knight = Orders.world().troops().add(TYPES.knight(), Side.RED, Orders.FIELD);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var defender = foot.state().troops().add(TYPES.knight(), Side.BLUE, target);
        var game = Orders.start(defender.state());
        var before = model(game);
        var refs = new ArrayList<>(refs(before, Orders.FIELD));
        var plan = strike(before, Orders.FIELD, target);
        var reversed = new LinkedHashSet<>(refs.reversed());
        assertEquals(plan, SingleStrikePass.INSTANCE.analyze(new ApproachQuery(before, Orders.FIELD,
                reversed, target, Set.of())).orElseThrow());
        var privateWorld = game.world().withBonuses(knight.id(), List.of(Bonus.COMMAND_4))
                .withBonuses(defender.id(), List.of(Bonus.INVULNERABILITY)).withRemainingMovement(knight.id(), 0);
        var privateGame = game.pickups().afterEvent(Side.RED, privateWorld, List.of());
        assertEquals(plan, strike(model(privateGame), Orders.FIELD, target));
        var exhausted = before.roster().fighter(refs.getFirst()).orElseThrow();
        var changed = before.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(exhausted.model().withRemainingMovement(1), exhausted.cell()))));
        assertTrue(SingleStrikePass.INSTANCE.analyze(new ApproachQuery(changed, Orders.FIELD,
                Set.copyOf(refs), target, Set.of())).isEmpty());
        assertFalse(plan.proposal().key().isBlank());
        assertEquals(Set.of(new HabitPattern(HabitAction.ATTACK, HabitContext.FIELD)), plan.proposal().habits());
    }

    private static void verifyHabit(GameState game, SingleStrike strike) {
        var baseline = new ResponseProposal("wait", ResponsePlan.NONE, new ResponseEvaluation.Outcomes(
                List.of(new ResponseOutcome(BigDecimal.ONE, Map.of(), ResponseOutcome.End.CONTINUES))),
                Set.of(), Set.of());
        var initial = InitialResponsePass.INSTANCE.analyze(new ResponseQuery(Side.RED, 50,
                Set.of(Side.RED, Side.BLUE), List.of(baseline, strike.proposal()), ResponseQuery.Mode.MODEL));
        var result = HabitResponsePass.INSTANCE.analyze(HabitResponseQuery.of(initial, graph(game)));
        var attack = result.included().stream().filter(option -> option.candidate().plan().equals(
                strike.proposal().plan())).findFirst().orElseThrow();
        assertEquals(1.0, attack.observations().doubleValue());
    }

    private static void assertP10(SingleStrike result) {
        var expected = BattleEstimate.distribute(result.approach().battle()).branches();
        assertEquals(expected.stream().map(item -> item.outcome()).toList(),
                result.branches().stream().map(item -> item.battle()).toList());
        assertEquals(expected.stream().map(item -> item.probability()).toList(),
                result.branches().stream().map(item -> item.value().probability()).toList());
        assertEquals(0, BigDecimal.ONE.compareTo(result.branches().stream().map(branch -> branch.value().probability())
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private static PositionGraph graph(GameState game) {
        return new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE));
    }

    private static PresumedPosition model(GameState game) {
        return PresumedPosition.from(graph(game), Side.RED);
    }

    private static Set<FighterRef> refs(PresumedPosition position, Cell from) {
        return position.roster().stack(from).stream().map(fighter -> fighter.reference())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static SingleStrike strike(PresumedPosition position, Cell from, Cell target) {
        return SingleStrikePass.INSTANCE.analyze(new ApproachQuery(position, from, refs(position, from),
                target, Set.of())).orElseThrow();
    }
}
