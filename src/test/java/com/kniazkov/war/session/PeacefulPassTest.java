package com.kniazkov.war.session;

import com.kniazkov.war.ai.composition.ActionContext;
import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.ThreatPass;
import com.kniazkov.war.ai.defense.ThreatQuery;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.peaceful.PeacefulBudget;
import com.kniazkov.war.ai.peaceful.PeacefulCatalogQuery;
import com.kniazkov.war.ai.peaceful.PeacefulPass;
import com.kniazkov.war.ai.peaceful.PeacefulQuery;
import com.kniazkov.war.ai.peaceful.PeacefulReason;
import com.kniazkov.war.ai.peaceful.PeacefulResult;
import com.kniazkov.war.ai.peaceful.PeacefulSearchStatus;
import com.kniazkov.war.ai.peaceful.PeacefulTargetReport;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import java.math.BigInteger;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Бюджетный перебор реальных небоевых ответов P14 на открытой расстановке. */
final class PeacefulPassTest {
    private static final Cell A = new Cell(2, 3);
    private static final Cell B = new Cell(3, 2);
    private static final Cell ENEMY = new Cell(5, 3);

    @Test
    void mandatoryReinforcementGetsOwnBudgetAndOriginFairnessWithRealArrival() {
        var a = Orders.world().troops().add(TYPES.spearman(), Side.RED, A);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, B);
        var foe = b.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var game = Orders.start(foe.state());
        var before = game.snapshot();
        var position = StrikeSeriesTest.model(game);
        var threat = threat(position, ENEMY, Orders.HOME);
        var report = report(position, 0, 2, 0, threat);
        var target = target(report, Orders.HOME);
        assertTrue(target.mandatory());
        assertEquals(2, target.attempts().size());
        assertEquals(Set.of(A, B), Set.copyOf(target.attempts().stream().map(item -> item.action().group().origin())
                .toList()));
        assertEquals(BigInteger.valueOf(2), target.count(PeacefulSearchStatus.AVAILABLE));
        assertEquals(2, report.proposals().size());
        assertTrue(report.proposals().stream().allMatch(item -> item.requiredTargets().equals(Set.of(Orders.HOME))));
        assertTrue(report.answers().stream().allMatch(item -> item.reasons().contains(PeacefulReason.REINFORCE)));
        assertTrue(report.omittedUnlistedTargets().signum() > 0);
        var moved = Orders.apply(game, Orders.to(Orders.HOME, a.id()));
        assertEquals(Orders.HOME, moved.world().troops().location(a.id()).orElseThrow());
        var context = ActionContext.start(position);
        var action = report.actions().getFirst();
        var available = (ActionEvaluation.Available) action.evaluate(context);
        var changed = context.apply(available.branches().getFirst());
        assertTrue(action.evaluate(changed) instanceof ActionEvaluation.Rejected);
        assertEquals(before, game.snapshot());
    }

    @Test
    void blockedMountainRouteIsUnknownAndUnlistedCandidatesAreExplicit() {
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(A, Terrain.PLAIN)
                .terrain(new Cell(10, 10), Terrain.PLAIN);
        var unit = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.spearman(), Side.RED, new Cell(10, 10));
        var position = StrikeSeriesTest.model(Orders.start(unit.state()));
        var result = report(position, 0, 1, 0);
        var last = target(result, Orders.HOME);
        assertEquals(BigInteger.ONE, last.count(PeacefulSearchStatus.UNKNOWN));
        assertEquals(BigInteger.ZERO, last.count(PeacefulSearchStatus.IMPOSSIBLE));
        assertTrue(last.count(PeacefulSearchStatus.OMITTED).signum() == 0);
        assertTrue(result.proposals().isEmpty());
    }

    @Test
    void ordinaryQuotaCyclesDestinationsAndHiddenChangesDoNotAffectResults() {
        var hero = Orders.world().troops().add(TYPES.knight(), Side.RED, A);
        var foot = hero.state().troops().add(TYPES.spearman(), Side.RED, B);
        var foe = foot.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var game = Orders.start(foe.state());
        var model = StrikeSeriesTest.model(game);
        var first = threat(model, ENEMY, Orders.HOME);
        var other = threat(model, ENEMY, B);
        var result = report(model, 3, 1, 12, first, other);
        var ordinary = result.targets().stream().filter(item -> !item.mandatory()).toList();
        assertEquals(3, ordinary.stream().mapToInt(item -> item.attempts().size()).sum());
        assertEquals(3, ordinary.stream().filter(item -> !item.attempts().isEmpty()).count());
        assertTrue(result.omitted().signum() > 0);
        assertEquals(result, report(model, 3, 1, 12, other, first));
        var changed = game.pickups().afterEvent(Side.RED, game.world().withBonuses(hero.id(), List.of(Bonus.FLIGHT))
                .withRemainingMovement(hero.id(), 0), List.of());
        assertEquals(result, report(StrikeSeriesTest.model(changed), 3, 1, 12, first, other));
    }

    @Test
    void mandatoryShipReinforcementReservesCarrierAndMatchesRealLanding() {
        var start = new Cell(9, 3);
        var berth = new Cell(8, 3);
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(start, Terrain.PLAIN);
        for (int x = 5; x <= berth.x(); x++) {
            map.terrain(new Cell(x, 3), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.ship(), Side.RED, berth);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, start);
        var game = Orders.start(foot.state());
        var position = StrikeSeriesTest.model(game);
        var result = report(position, 0, 1, 0);
        var report = target(result, Orders.HOME);
        assertEquals(BigInteger.ONE, report.count(PeacefulSearchStatus.AVAILABLE));
        var branch = ((ActionEvaluation.Available) result.actions().getFirst().evaluate(ActionContext.start(position)))
                .branches().getFirst();
        assertTrue(branch.reserved().containsAll(StrikeSeriesTest.refs(position, berth)));
        var actual = Orders.apply(game, Orders.to(berth, foot.id()));
        actual = Orders.apply(actual, Orders.to(new Cell(5, 3), foot.id(), ship.id()));
        actual = Orders.apply(actual, Orders.to(Orders.HOME, foot.id()));
        assertEquals(Orders.HOME, actual.world().troops().location(foot.id()).orElseThrow());
        var ref = StrikeSeriesTest.refs(position, start).iterator().next();
        assertEquals(actual.world().unit(foot.id()).orElseThrow().remainingMovement(),
                branch.position().roster().fighter(ref).orElseThrow().model().remainingMovement());
    }

    private static PeacefulResult report(PresumedPosition position, int ordinary, int mandatory, int targets,
                                         ThreatResult... threats) {
        return PeacefulPass.INSTANCE.analyze(new PeacefulQuery(new PeacefulCatalogQuery(position, List.of(threats),
                targets), new PeacefulBudget(ordinary, mandatory)));
    }

    private static PeacefulTargetReport target(PeacefulResult result, Cell cell) {
        return result.targets().stream().filter(item -> item.target().equals(cell)).findFirst().orElseThrow();
    }

    private static ThreatResult threat(PresumedPosition position, Cell source, Cell target) {
        var group = new ThreatCandidate(Side.BLUE, source, StrikeSeriesTest.refs(position, source), target, Set.of());
        return ThreatPass.INSTANCE.analyze(new ThreatQuery(position, List.of(group), 1)).getFirst();
    }
}
