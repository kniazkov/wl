package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.route.RoutePass;
import com.kniazkov.war.ai.route.RouteQuery;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.session.position.SessionPosition;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Переходы условной расстановки сопоставлены с общими правилами и реальными приказами. */
final class PresumedTransitionTest {
    @Test
    void p03MovementUsesLocalIdsAndRetainsConditionalRemainingNotObservedValue() {
        var addition = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var game = Orders.start(addition.state());
        var position = model(game);
        var local = position.roster().stack(Orders.FIELD).getFirst().model();
        var target = new Cell(12, 10);
        var route = RoutePass.INSTANCE.analyze(new RouteQuery(position.inspection(), Orders.FIELD, target,
                Set.of(local.id()), List.of()));
        assertEquals(RouteForecast.Status.REACHED, route.status());
        var remaining = route.lastStep().orElseThrow().after().get(local.id());
        var changed = position.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(local.withRemainingMovement(remaining), target))));
        var actual = Orders.apply(game, Orders.to(target, addition.id()));
        assertEquals(actual.world().unit(addition.id()).orElseThrow().remainingMovement(),
                changed.board().units(target).getFirst().remainingMovement());
        assertEquals(FighterKnowledge.UNKNOWN, changed.roster().fighter(local.id()).orElseThrow().knowledge());
        assertTrue(changed.roster().fighter(local.id()).orElseThrow().knowledge().movement().isEmpty());
        assertTrue(changed.roster().stack(Orders.FIELD).isEmpty());
        assertEquals(position.roster().identities(), changed.roster().identities());
        assertEquals(local.remainingMovement(), position.board().units(Orders.FIELD).getFirst().remainingMovement());
        assertEquals(position, model(game));
        assertEquals(changed, position.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(local.withRemainingMovement(remaining), target)))));
        assertThrows(IllegalArgumentException.class, () -> changed.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(local, Orders.FIELD)))));
    }

    @Test
    void p07AndP10EmptyLastCastleMatchesRealCaptureAndRemovesDisbandedTroops() {
        var source = new Cell(27, 28);
        var attacker = Orders.world().troops().add(TYPES.cavalry(), Side.RED, source);
        var disbanded = attacker.state().troops().add(TYPES.spearman(), Side.BLUE, new Cell(30, 30));
        var game = Orders.start(disbanded.state());
        var position = model(game);
        var local = position.roster().stack(source).getFirst();
        var p07 = AssaultPass.INSTANCE.analyze(new AssaultQuery(position.inspection(), source,
                Set.of(local.model().id()), Orders.ENEMY, AssaultQuery.Moment.CURRENT, Set.of()));
        assertEquals(0, p07.time().orElseThrow());
        var scenario = position.battle(source, Set.of(local.reference()), Orders.ENEMY);
        var distribution = BattleEstimate.distribute(scenario);
        assertEquals(1, distribution.branches().size());
        var branch = distribution.branches().getFirst();
        assertEquals(0, BigDecimal.ONE.compareTo(branch.probability()));
        var changed = position.afterBattle(scenario, branch.outcome());
        var actual = Orders.apply(game, Orders.to(Orders.ENEMY, attacker.id()));
        assertEquals(actual.world().castles().at(Orders.ENEMY).owner(), changed.ownerAt(Orders.ENEMY).orElseThrow());
        assertEquals(actual.world().castles().at(Orders.ENEMY).fortification(),
                changed.castles().get(Orders.ENEMY).walls());
        assertEquals(actual.world().unit(attacker.id()).orElseThrow().remainingMovement(),
                changed.board().units(Orders.ENEMY).getFirst().remainingMovement());
        assertTrue(changed.castles().get(Orders.ENEMY).order().orElseThrow().isEmpty());
        assertTrue(actual.world().unit(disbanded.id()).isEmpty());
        var lost = new FighterRef.Own(disbanded.id());
        assertTrue(changed.roster().local(lost).isPresent());
        assertTrue(changed.roster().fighter(lost).isEmpty());
        assertEquals(Set.of(Side.RED), changed.active());
        assertEquals(position.roster().identities(), changed.roster().identities());
        assertEquals(changed, position.afterBattle(scenario, branch.outcome()));
        assertEquals(Side.BLUE, position.ownerAt(Orders.ENEMY).orElseThrow());
        assertEquals(position, model(game));
    }

    @Test
    void fieldBattleRetainsBothProbabilityBranchesAndValidatesBranchOrigin() {
        var target = new Cell(11, 10);
        var attacker = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var defender = attacker.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var game = Orders.start(defender.state());
        var position = model(game);
        var ref = position.roster().stack(Orders.FIELD).getFirst().reference();
        var scenario = position.battle(Orders.FIELD, Set.of(ref), target);
        var branches = BattleEstimate.distribute(scenario).branches();
        assertEquals(2, branches.size());
        for (var branch : branches) {
            var changed = position.afterBattle(scenario, branch.outcome());
            assertEquals(branch.outcome().owner(), changed.ownerAt(target));
            assertEquals(1, changed.roster().stacks().values().stream().flatMap(List::stream).count());
            assertEquals(position.roster().identities(), changed.roster().identities());
            assertThrows(IllegalArgumentException.class, () -> changed.afterBattle(scenario, branch.outcome()));
        }
        assertFalse(position.roster().stack(Orders.FIELD).isEmpty());
        assertFalse(position.roster().stack(target).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> position.battle(Orders.FIELD, Set.of(ref), Orders.ENEMY));
        var missing = new UnitId(999999);
        assertThrows(IllegalArgumentException.class, () -> position.advance(new ProjectionDelta(List.of(),
                Set.of(missing), Map.of(), Set.of(), Set.of(), Set.of())));
    }

    private static PresumedPosition model(GameState game) {
        var graph = new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE));
        return PresumedPosition.from(graph, Side.RED);
    }
}
