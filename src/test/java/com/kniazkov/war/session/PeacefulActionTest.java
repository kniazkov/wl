package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.composition.CompositionPass;
import com.kniazkov.war.ai.composition.CompositionQuery;
import com.kniazkov.war.ai.composition.ActionStatus;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.offense.OffensiveGroup;
import com.kniazkov.war.ai.peaceful.PeacefulAction;
import com.kniazkov.war.ai.peaceful.PeacefulEvaluation;
import com.kniazkov.war.ai.peaceful.PeacefulReason;
import com.kniazkov.war.ai.projection.CastleChange;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.response.HabitPattern;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Точное физическое перемещение и его смысловые признаки в P14. */
final class PeacefulActionTest {
    private static final Cell FIELD = new Cell(10, 10);
    private static final Cell ENEMY = new Cell(11, 10);
    private static final Cell AWAY = new Cell(9, 10);
    private static final Cell THIRD = new Cell(20, 20);

    @Test
    void samePhysicalActionWithSeveralReasonsMatchesRealObservedRetreat() {
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var enemy = foot.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var game = Orders.start(enemy.state());
        var before = game.snapshot();
        var model = StrikeSeriesTest.model(game);
        var context = ActionContext.start(model);
        var threat = threat(model, ENEMY, FIELD);
        var retreat = action(model, FIELD, AWAY, Set.of(PeacefulReason.RETREAT), threat);
        var march = action(model, FIELD, AWAY, Set.of(PeacefulReason.MARCH, PeacefulReason.RETREAT), threat);
        var first = retreat.detailed(context);
        var second = march.detailed(context);
        assertEquals(PeacefulEvaluation.Status.AVAILABLE, first.status());
        assertEquals(available(first).proposal(), available(second).proposal());
        assertEquals(available(first).branches(), available(second).branches());
        assertEquals(Set.of(PeacefulReason.RETREAT), first.reasons());
        assertEquals(Set.of(PeacefulReason.RETREAT, PeacefulReason.MARCH), second.reasons());
        assertEquals(Set.of(new HabitPattern(HabitAction.RETREAT, HabitContext.FIELD)),
                available(first).proposal().habits());
        var actual = Orders.apply(game, Orders.to(AWAY, foot.id()));
        var observations = new SessionPosition(actual).forPlayer(Side.BLUE).observations();
        assertEquals(1, observations.get(new Observation(Side.RED, HabitAction.RETREAT, HabitContext.FIELD, 1)));
        assertEquals(AWAY, actual.world().troops().location(foot.id()).orElseThrow());
        assertEquals(before, game.snapshot());
    }

    @Test
    void onePointRoadMoveIsMarchEvenIfAReasonSaysRetreatAndBranchCanBecomeStale() {
        var map = Orders.map().road(AWAY);
        var foot = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.spearman(), Side.RED, FIELD);
        var enemy = foot.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var game = Orders.start(enemy.state());
        var model = StrikeSeriesTest.model(game);
        var ref = StrikeSeriesTest.refs(model, FIELD).iterator().next();
        var unit = model.roster().fighter(ref).orElseThrow().model();
        var exhausted = model.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(unit.withRemainingMovement(1), FIELD))));
        var action = action(model, FIELD, AWAY, Set.of(PeacefulReason.RETREAT), threat(model, ENEMY, FIELD));
        var result = action.detailed(ActionContext.start(exhausted));
        assertEquals(Set.of(new HabitPattern(HabitAction.MARCH, HabitContext.TRAVEL)),
                available(result).proposal().habits());
        var moved = available(result).branches().getFirst().position();
        assertEquals(0, moved.roster().fighter(ref).orElseThrow().model().remainingMovement());
        assertEquals(PeacefulEvaluation.Status.STALE, action.detailed(ActionContext.start(moved)).status());
        var empty = model.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(unit.withRemainingMovement(0), FIELD))));
        assertEquals(PeacefulEvaluation.Status.UNKNOWN, action.detailed(ActionContext.start(empty)).status());
        var blocked = new ActionContext(model, ActionContext.start(model).budget(), Set.of(ref));
        assertEquals(PeacefulEvaluation.Status.IMPOSSIBLE, action.detailed(blocked).status());
    }

    @Test
    void reinforcementArrivesBeforeThreatAndLastCastleObligationIsRecomputed() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, THIRD));
        var castles = new HashMap<>(Orders.castles());
        castles.put(THIRD, CastleState.neutral(new CastleSpec(35, List.of(TYPES.spearman())), 1));
        var source = new Cell(2, 3);
        var foe = new Cell(5, 3);
        var foot = new WorldState(map.build(), castles).troops().add(TYPES.spearman(), Side.RED, source);
        var blue = foot.state().troops().add(TYPES.spearman(), Side.BLUE, foe);
        var game = Orders.start(blue.state());
        var model = StrikeSeriesTest.model(game);
        var action = action(model, source, Orders.HOME, Set.of(PeacefulReason.REINFORCE, PeacefulReason.DEFEND),
                threat(model, foe, Orders.HOME));
        var result = action.detailed(ActionContext.start(model));
        assertEquals(new TurnMoment(1, Side.RED), result.arrival().orElseThrow());
        assertEquals(new TurnMoment(1, Side.BLUE), result.threats().getFirst().deadline().orElseThrow());
        assertEquals(Set.of(Orders.HOME), available(result).proposal().requiredTargets());
        assertTrue(result.reasons().containsAll(Set.of(PeacefulReason.DEFEND, PeacefulReason.REINFORCE)));
        var moved = Orders.apply(game, Orders.to(Orders.HOME, foot.id()));
        assertEquals(Orders.HOME, moved.world().troops().location(foot.id()).orElseThrow());
        var captured = model.advance(new ProjectionDelta(List.of(), Set.of(),
                Map.of(THIRD, new CastleChange(Side.RED, 0)), Set.of(), Set.of(), Set.of()));
        var changed = action.detailed(ActionContext.start(captured));
        assertTrue(available(changed).proposal().requiredTargets().isEmpty());
        assertEquals(available(result).proposal().plan(), available(changed).proposal().plan());
    }

    @Test
    void realShipTransferAndStationaryCarrierConflictUseSameReplay() {
        var start = new Cell(5, 10);
        var berth = new Cell(6, 10);
        var shore = new Cell(10, 10);
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(start, Terrain.PLAIN).terrain(shore, Terrain.PLAIN);
        for (int x = berth.x(); x < shore.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.ship(), Side.RED, berth);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, start);
        var game = Orders.start(foot.state());
        var model = StrikeSeriesTest.model(game);
        var boat = StrikeSeriesTest.refs(model, berth).iterator().next();
        var action = action(model, start, shore, Set.of(PeacefulReason.MARCH));
        var context = ActionContext.start(model);
        var evaluated = action.detailed(context);
        var branch = available(evaluated).branches().getFirst();
        assertTrue(branch.reserved().contains(boat));
        assertEquals(Set.of(new HabitPattern(HabitAction.MARCH, HabitContext.TRAVEL)),
                available(evaluated).proposal().habits());
        var actual = Orders.apply(game, Orders.to(berth, foot.id()));
        actual = Orders.apply(actual, Orders.to(new Cell(9, 10), ship.id(), foot.id()));
        actual = Orders.apply(actual, Orders.to(shore, foot.id()));
        assertEquals(shore, actual.world().troops().location(foot.id()).orElseThrow());
        assertEquals(actual.world().unit(foot.id()).orElseThrow().remainingMovement(),
                branch.position().roster().fighter(action.group().members().iterator().next()).orElseThrow()
                        .model().remainingMovement());
        var reserved = new ActionContext(model, context.budget(), Set.of(boat));
        assertEquals(PeacefulEvaluation.Status.UNKNOWN, action.detailed(reserved).status());
        var composition = CompositionPass.INSTANCE.analyze(new CompositionQuery(context, List.of(action, action)));
        assertEquals(ActionStatus.IMPOSSIBLE, composition.status());
    }

    @Test
    void privateParametersAndPermutedThreatsDoNotChangeEvaluatedAction() {
        var hero = Orders.world().troops().add(TYPES.knight(), Side.RED, FIELD);
        var foe = hero.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var game = Orders.start(foe.state());
        var hidden = game.world().withBonuses(hero.id(), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .withRemainingMovement(hero.id(), 1).troops().assign(Side.RED, Set.of(hero.id()), List.of(AWAY));
        var changed = game.pickups().afterEvent(Side.RED, hidden, List.of());
        var before = changed.snapshot();
        var model = StrikeSeriesTest.model(game);
        var second = StrikeSeriesTest.model(changed);
        var first = threat(model, ENEMY, FIELD);
        var other = threat(model, ENEMY, AWAY);
        var a = action(model, FIELD, AWAY, Set.of(PeacefulReason.MARCH), first, other);
        var b = action(second, FIELD, AWAY, Set.of(PeacefulReason.MARCH), other, first);
        assertEquals(a, b);
        assertEquals(a.detailed(ActionContext.start(model)), b.detailed(ActionContext.start(second)));
        assertEquals(before, changed.snapshot());
    }

    @Test
    void hostileAndFullDestinationsAreImpossibleRatherThanUnverifiedRoutes() {
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var world = foot.state();
        for (int i = 0; i < 8; i++) {
            world = world.troops().add(TYPES.spearman(), Side.RED, AWAY).state();
        }
        var enemy = world.troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var model = StrikeSeriesTest.model(Orders.start(enemy.state()));
        var context = ActionContext.start(model);
        assertEquals(PeacefulEvaluation.Status.IMPOSSIBLE,
                action(model, FIELD, AWAY, Set.of(PeacefulReason.REINFORCE)).detailed(context).status());
        assertEquals(PeacefulEvaluation.Status.IMPOSSIBLE,
                action(model, FIELD, ENEMY, Set.of(PeacefulReason.MARCH)).detailed(context).status());
    }

    private static ActionEvaluation.Available available(PeacefulEvaluation result) {
        return (ActionEvaluation.Available) result.action();
    }

    private static ThreatCandidate threat(PresumedPosition model, Cell origin, Cell target) {
        return new ThreatCandidate(Side.BLUE, origin, StrikeSeriesTest.refs(model, origin), target, Set.of());
    }

    private static PeacefulAction action(PresumedPosition model, Cell origin, Cell target,
                                          Set<PeacefulReason> reasons, ThreatCandidate... threats) {
        return new PeacefulAction(new OffensiveGroup(origin, StrikeSeriesTest.refs(model, origin)),
                target, reasons, List.of(threats));
    }
}
