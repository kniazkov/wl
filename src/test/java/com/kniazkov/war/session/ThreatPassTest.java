package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.ThreatPass;
import com.kniazkov.war.ai.defense.ThreatQuery;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.defense.ThreatResult.Status;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** P07 на изменяемых условных ветвях с открытыми фактами, не на закрытом мире. */
final class ThreatPassTest {
    private static final Cell GOAL = new Cell(12, 10);
    private static final Cell START = new Cell(5, 10);
    private static final Cell FIELD = new Cell(10, 10);
    private static final Cell NEAR = new Cell(11, 10);

    @Test
    void waterThreatUsesTheRealShipAndItsReservation() {
        var map = AssaultFixtures.mountains(GOAL);
        for (int x = START.x(); x < GOAL.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, GOAL).troops().add(TYPES.ship(), Side.RED, START);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, START);
        var game = Orders.start(foot.state());
        var model = StrikeSeriesTest.model(game);
        var group = model.roster().stack(START);
        var fighter = group.stream().filter(item -> item.model().type().equals(TYPES.spearman()))
                .findFirst().orElseThrow().reference();
        var carrier = group.stream().filter(item -> item.model().type().equals(TYPES.ship()))
                .findFirst().orElseThrow().reference();
        var free = candidate(Side.RED, START, Set.of(fighter), GOAL);
        var reserved = new ThreatCandidate(Side.RED, START, Set.of(fighter), GOAL, Set.of(carrier));
        var result = check(model, free);
        assertEquals(new TurnMoment(1, Side.RED), result.deadline().orElseThrow());
        assertTrue(result.plan().orElseThrow().carriers().contains(model.roster().local(carrier).orElseThrow()));
        assertEquals(Status.UNKNOWN, check(model, reserved).status());
        var real = AssaultFixtures.plan(game, Set.of(foot.id()), GOAL, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(real.round(), result.plan().orElseThrow().round());
        assertEquals(Side.RED, AssaultFixtures.run(game, real, 0, 0).world().castles().at(GOAL).owner());
    }

    @Test
    void mountainsGiveUnknownNotAnImpossibleGuaranteeAndBudgetIsExplicit() {
        var map = AssaultFixtures.mountains(GOAL).terrain(START, Terrain.PLAIN);
        var foot = AssaultFixtures.world(map, GOAL).troops().add(TYPES.spearman(), Side.RED, START);
        var game = Orders.start(foot.state());
        var model = StrikeSeriesTest.model(game);
        var refs = StrikeSeriesTest.refs(model, START);
        var threat = candidate(Side.RED, START, refs, GOAL);
        var friendly = candidate(Side.RED, START, refs, Orders.HOME);
        assertEquals(Status.UNKNOWN, check(model, threat).status());
        assertEquals(Status.IMPOSSIBLE, check(model, friendly).status());
        var query = new ThreatQuery(model, List.of(threat, friendly, threat), 0);
        var reports = ThreatPass.INSTANCE.analyze(query);
        assertEquals(2, reports.size());
        assertEquals(reports, ThreatPass.INSTANCE.analyze(new ThreatQuery(model, List.of(friendly, threat), 0)));
        assertTrue(reports.stream().anyMatch(item -> item.status() == Status.OMITTED));
        assertTrue(reports.stream().allMatch(item -> item.deadline().isEmpty()));
        assertTrue(AssaultFixtures.plan(game, Set.of(foot.id()), GOAL, Moment.CURRENT, Set.of()).best().isEmpty());
    }

    @Test
    void otherColorUsesNextFullTurnAndEarlierColorRollsIntoNextRound() {
        var red = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var blackHome = red.state().withCastleOwner(Orders.ENEMY, Side.BLACK);
        var black = blackHome.troops().add(TYPES.spearman(), Side.BLACK, NEAR);
        var game = Orders.start(black.state().economy().credit(Side.BLACK, 2000));
        var redModel = model(game, Side.BLACK, Side.RED);
        var blackModel = model(game, Side.RED, Side.BLACK);
        var redThreat = candidate(Side.RED, FIELD, StrikeSeriesTest.refs(blackModel, FIELD), NEAR);
        var blackThreat = candidate(Side.BLACK, NEAR, StrikeSeriesTest.refs(redModel, NEAR), FIELD);
        var later = check(redModel, blackThreat);
        var next = check(blackModel, redThreat);
        assertEquals(new TurnMoment(1, Side.BLACK), later.deadline().orElseThrow());
        assertEquals(new TurnMoment(2, Side.RED), next.deadline().orElseThrow());
        assertEquals(Moment.FULL_TURN, next.movement());
        assertEquals(Moment.FULL_TURN, later.movement());
        assertEquals(new TurnMoment(1, Side.RED), check(redModel,
                candidate(Side.RED, FIELD, StrikeSeriesTest.refs(redModel, FIELD), NEAR)).deadline().orElseThrow());
        var blackTurn = Orders.advance(Orders.apply(game, EndTurn.INSTANCE));
        var actual = Orders.apply(blackTurn, Side.BLACK, Orders.to(FIELD, black.id()));
        var waiting = actual.world().snapshot().orders().orderOf(black.id());
        if (waiting.filter(order -> order.goal().awaiting()).isPresent()) {
            actual = Orders.apply(actual, Side.BLACK, Go.INSTANCE);
        }
        // У смежного поля ядро может выполнить поединок сразу.
        assertTrue(actual.world().unit(red.id()).isEmpty() || actual.world().unit(black.id()).isEmpty());
    }

    @Test
    void changedBranchKeepsActorSpentPointsAndPublicPositionIsUsedByOtherColor() {
        var red = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var blue = red.state().troops().add(TYPES.spearman(), Side.BLUE, NEAR);
        var game = Orders.start(blue.state());
        var model = StrikeSeriesTest.model(game);
        var redRefs = StrikeSeriesTest.refs(model, FIELD);
        var blueThreat = candidate(Side.BLUE, NEAR, StrikeSeriesTest.refs(model, NEAR), FIELD);
        var redThreat = candidate(Side.RED, FIELD, redRefs, NEAR);
        var unit = model.roster().fighter(redRefs.iterator().next()).orElseThrow().model();
        var tired = model.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(unit.withRemainingMovement(0), FIELD))));
        assertEquals(new TurnMoment(2, Side.RED), check(tired, redThreat).deadline().orElseThrow());
        assertEquals(Moment.CURRENT, check(tired, redThreat).movement());
        assertEquals(new TurnMoment(1, Side.BLUE), check(tired, blueThreat).deadline().orElseThrow());
        var shifted = model.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(unit.withRemainingMovement(10), new Cell(9, 10)))));
        assertEquals(Status.IMPOSSIBLE, check(shifted, blueThreat).status());
        assertEquals(Status.POSSIBLE, check(model, blueThreat).status());
        assertEquals(unit, model.roster().fighter(redRefs.iterator().next()).orElseThrow().model());
    }

    @Test
    void privateObserversPointsBonusAndOrdersCannotChangeThreatOrBecomeAvailable() {
        var red = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var blue = red.state().troops().add(TYPES.knight(), Side.BLUE, NEAR);
        var game = Orders.start(blue.state());
        var hidden = game.world().withRemainingMovement(blue.id(), 0)
                .withBonuses(blue.id(), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .troops().assign(Side.BLUE, Set.of(blue.id()), List.of(new Cell(12, 10)));
        var changed = game.pickups().afterEvent(Side.RED, hidden, List.of());
        var first = StrikeSeriesTest.model(game);
        var second = StrikeSeriesTest.model(changed);
        var threat = candidate(Side.BLUE, NEAR, Set.of(new FighterRef.Own(blue.id())), FIELD);
        var before = changed.snapshot();
        assertEquals(check(first, threat), check(second, threat));
        assertEquals(first, second);
        var view = second.inspection(Side.BLUE);
        assertTrue(view.ownOrders().isEmpty());
        assertTrue(view.ownStack(NEAR).orElseThrow().units().getFirst().bonuses().isEmpty());
        assertEquals(TYPES.knight().movement(), view.ownStack(NEAR).orElseThrow().units().getFirst()
                .remainingMovement());
        assertThrows(UnsupportedOperationException.class, view::gold);
        assertEquals(before, changed.snapshot());
    }

    private static PresumedPosition model(GameState game, Side observer, Side actor) {
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(observer)), actor);
    }

    private static ThreatCandidate candidate(Side side, Cell origin, Set<FighterRef> refs, Cell target) {
        return new ThreatCandidate(side, origin, refs, target, Set.of());
    }

    private static ThreatResult check(PresumedPosition position, ThreatCandidate candidate) {
        return ThreatPass.INSTANCE.analyze(new ThreatQuery(position, List.of(candidate), 1)).getFirst();
    }
}
