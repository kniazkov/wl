package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.ThreatCandidate;
import com.kniazkov.war.ai.defense.ThreatPass;
import com.kniazkov.war.ai.defense.ThreatQuery;
import com.kniazkov.war.ai.defense.ThreatResult;
import com.kniazkov.war.ai.offense.OffensiveCatalogPass;
import com.kniazkov.war.ai.peaceful.PeacefulCatalog;
import com.kniazkov.war.ai.peaceful.PeacefulCatalogPass;
import com.kniazkov.war.ai.peaceful.PeacefulCatalogQuery;
import com.kniazkov.war.ai.peaceful.PeacefulReason;
import com.kniazkov.war.ai.peaceful.PeacefulStack;
import com.kniazkov.war.ai.peaceful.PeacefulTarget;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Небоевой структурный перебор P14, не подтверждение пути. */
final class PeacefulCatalogTest {
    private static final Cell FIELD = new Cell(10, 10);
    private static final Cell ENEMY = new Cell(11, 10);
    private static final Cell RUINS = new Cell(10, 9);
    private static final Cell MOUNTAIN = new Cell(9, 10);
    private static final Cell BRIDGE = new Cell(9, 11);

    @Test
    void threatAndReinforcementReasonsMergeAndMandatoryCastleSurvivesZeroQuota() {
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, FIELD);
        var foe = foot.state().troops().add(TYPES.knight(), Side.BLUE, ENEMY);
        var game = Orders.start(foe.state());
        var before = game.snapshot();
        var model = StrikeSeriesTest.model(game);
        var threat = threat(model, Side.BLUE, ENEMY, FIELD, 1);
        assertEquals(ThreatResult.Status.POSSIBLE, threat.status());
        var report = catalog(model, 32, threat);
        var stack = stack(report, FIELD);
        var castle = target(stack, Orders.HOME);
        assertTrue(castle.mandatory());
        assertTrue(castle.reasons().containsAll(Set.of(PeacefulReason.RETREAT, PeacefulReason.REINFORCE)));
        assertEquals(1, stack.targets().stream().filter(item -> item.cell().equals(Orders.HOME)).count());
        assertEquals(1, stack.groupsFor(model, castle).size());
        var limited = catalog(model, 0, threat);
        assertEquals(Set.of(Orders.HOME), limited.mandatoryTargets());
        assertEquals(List.of(castle), stack(limited, FIELD).targets());
        assertTrue(stack(limited, FIELD).omittedTargets() > 0);
        assertEquals(before, game.snapshot());
    }

    @Test
    void knownFieldDefenseAndBridgeAreDifferentFromAttacksOrGuardedSites() {
        var map = Orders.map().place(new MapObject(MapObject.Type.RUINS, RUINS))
                .terrain(MOUNTAIN, Terrain.MOUNTAINS).terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE);
        var world = new WorldState(map.build(), Orders.castles(), Map.of(RUINS,
                new RuinsSpec(TYPES.dragon(), new GoldReward(2500))));
        var foot = world.troops().add(TYPES.spearman(), Side.RED, FIELD);
        var reserve = foot.state().troops().add(TYPES.spearman(), Side.RED, new Cell(8, 10));
        var enemy = reserve.state().troops().add(TYPES.spearman(), Side.BLUE, ENEMY);
        var model = StrikeSeriesTest.model(Orders.start(enemy.state()));
        var possible = threat(model, Side.BLUE, ENEMY, FIELD, 1);
        var omitted = threat(model, Side.BLUE, ENEMY, FIELD, 0);
        var result = catalog(model, 32, possible, omitted);
        var other = stack(result, new Cell(8, 10));
        var defense = target(other, FIELD);
        assertEquals(PeacefulTarget.Threat.POSSIBLE, defense.threat());
        assertTrue(defense.reasons().containsAll(Set.of(PeacefulReason.DEFEND, PeacefulReason.REINFORCE)));
        assertEquals(PeacefulTarget.Threat.UNKNOWN, target(stack(catalog(model, 32, omitted),
                new Cell(8, 10)), FIELD).threat());
        assertTrue(target(stack(result, FIELD), BRIDGE).reasons().contains(PeacefulReason.DEFEND));
        assertTrue(stack(result, FIELD).targets().stream().noneMatch(item ->
                Set.of(FIELD, ENEMY, RUINS, MOUNTAIN).contains(item.cell())));
        assertEquals(result, catalog(model, 32, omitted, possible));
    }

    @Test
    void sharedCompositionsAndNoMovementKeepExplicitStructuralOmissions() {
        var world = Orders.world();
        for (int i = 0; i < 32; i++) {
            world = world.troops().add(TYPES.spearman(), Side.RED, Orders.HOME).state();
        }
        var model = StrikeSeriesTest.model(Orders.start(world));
        var report = catalog(model, 2);
        var stack = stack(report, Orders.HOME);
        var offense = OffensiveCatalogPass.INSTANCE.analyze(model).stacks().getFirst();
        assertEquals(offense.groups(), stack.groups());
        assertEquals(offense.omitted(), stack.omittedGroups());
        assertTrue(stack.omittedGroups() > 0);
        var exhausted = model.roster().stack(Orders.HOME).stream().map(item ->
                new PlacedFighter(item.model().withRemainingMovement(0), Orders.HOME)).toList();
        var tired = model.advance(ProjectionDelta.movement(exhausted));
        var stopped = stack(catalog(tired, 32), Orders.HOME);
        assertTrue(stopped.groups().isEmpty());
        assertTrue(stopped.targets().isEmpty());
        assertEquals(Set.of(Orders.HOME), catalog(tired, 0).mandatoryTargets());
    }

    @Test
    void privatePointsBonusesAndOrdersDoNotChangeCatalogAndRealMoveReachesBridge() {
        var map = Orders.map().terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE);
        var hero = new WorldState(map.build(), Orders.castles()).troops().add(TYPES.knight(), Side.RED, FIELD);
        var game = Orders.start(hero.state());
        var modified = game.world().withRemainingMovement(hero.id(), 0)
                .withBonuses(hero.id(), List.of(Bonus.FLIGHT, Bonus.MOVEMENT))
                .troops().assign(Side.RED, Set.of(hero.id()), List.of(BRIDGE));
        var changed = game.pickups().afterEvent(Side.RED, modified, List.of());
        var first = StrikeSeriesTest.model(game);
        var second = StrikeSeriesTest.model(changed);
        var before = changed.snapshot();
        assertEquals(catalog(first, 32), catalog(second, 32));
        var stack = stack(catalog(first, 32), FIELD);
        var bridge = target(stack, BRIDGE);
        assertFalse(stack.groupsFor(first, bridge).isEmpty());
        var moved = Orders.apply(game, Orders.to(BRIDGE, hero.id()));
        assertEquals(BRIDGE, moved.world().troops().location(hero.id()).orElseThrow());
        assertEquals(before, changed.snapshot());
    }

    @Test
    void longerApproachFromP07AddsItsStagingCellWithoutReplayingCombat() {
        var goal = new Cell(15, 10);
        var map = AssaultFixtures.mountains(goal);
        for (int x = FIELD.x(); x < goal.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.PLAIN);
        }
        var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var model = StrikeSeriesTest.model(Orders.start(foot.state()));
        var proposed = threat(model, Side.RED, FIELD, goal, 1);
        var approach = proposed.plan().orElseThrow().approach();
        var catalog = catalog(model, 32, proposed);
        var stack = stack(catalog, FIELD);
        assertTrue(target(stack, approach).reasons().contains(PeacefulReason.ADVANCE));
        assertTrue(stack.targets().stream().noneMatch(item -> item.cell().equals(goal)));
        assertEquals(Side.BLUE, model.ownerAt(goal).orElseThrow());
    }

    private static ThreatResult threat(PresumedPosition position, Side side, Cell origin, Cell target, int budget) {
        var group = new ThreatCandidate(side, origin, StrikeSeriesTest.refs(position, origin), target, Set.of());
        return ThreatPass.INSTANCE.analyze(new ThreatQuery(position, List.of(group), budget)).getFirst();
    }

    private static PeacefulCatalog catalog(PresumedPosition position, int quota, ThreatResult... threats) {
        return PeacefulCatalogPass.INSTANCE.analyze(new PeacefulCatalogQuery(position, List.of(threats), quota));
    }

    private static PeacefulStack stack(PeacefulCatalog catalog, Cell origin) {
        return catalog.stacks().stream().filter(item -> item.origin().equals(origin)).findFirst().orElseThrow();
    }

    private static PeacefulTarget target(PeacefulStack stack, Cell cell) {
        return stack.targets().stream().filter(item -> item.cell().equals(cell)).findFirst().orElseThrow();
    }
}
