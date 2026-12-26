package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.CastleChange;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.PresumedStrengthPass;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.ai.strike.SingleStrikePass;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.strength.SideScore;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P12 для предполагаемой позиции, общий P08 и реальные сроки P07 без закрытых сведений. */
final class PresumedStrengthTest {
    private static final Cell FRONT = new Cell(27, 28);

    @Test
    void sameKnownValuesAsP12AndUnknownBonusesDoNotIncreaseStrength() {
        var spec = new CastleSpec(35, List.of(TYPES.spearman(), TYPES.griffin()));
        var castles = Map.of(Orders.HOME, CastleState.starting(spec, Side.RED),
                Orders.ENEMY, CastleState.starting(spec, Side.BLUE));
        var world = new WorldState(Orders.map().build(), castles).withCastleOwner(Orders.HOME, Side.BLUE)
                .withCastleOwner(Orders.HOME, Side.RED);
        for (int i = 0; i < 4; i++) {
            world = world.troops().add(TYPES.cavalry(), Side.RED, FRONT).state();
        }
        var hero = world.troops().add(TYPES.knight(), Side.RED, FRONT);
        var game = Orders.start(hero.state());
        var before = model(game);
        var estimated = PresumedStrengthPass.INSTANCE.analyze(before);
        assertEquals(new SideScore(30, 10, 2), estimated.score());
        assertEquals(SideStrengthPass.INSTANCE.analyze(graph(game, Side.RED)).score(Side.RED), estimated.score());
        assertEquals(SideStrengthPass.INSTANCE.analyze(graph(game, Side.BLUE)).score(Side.RED), estimated.score());
        assertEquals(5, estimated.army().orElseThrow().overall().contributions().size());
        assertTrue(estimated.army().orElseThrow().overall().contributions().keySet().stream()
                .allMatch(ref -> ref instanceof FighterRef.Visible));
        var changed = game.world().withBonuses(hero.id(), List.of(Bonus.COMMAND_4, Bonus.MOVEMENT))
                .withRemainingMovement(hero.id(), 0).economy().credit(Side.RED, 999)
                .castles().order(Side.RED, Orders.HOME, TYPES.spearman())
                .troops().assign(Side.RED, Set.of(hero.id()), List.of(new Cell(26, 28)));
        var hidden = game.pickups().afterEvent(Side.RED, changed, List.of());
        assertEquals(estimated, PresumedStrengthPass.INSTANCE.analyze(model(hidden)));
        assertEquals(before, model(game));
    }

    @Test
    void conditionalCaptureChangesCitiesAndTargetsButKeepsTheOriginalFighterReference() {
        var other = new Cell(40, 40);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, other)).build();
        var castles = new HashMap<>(Orders.castles());
        castles.put(other, CastleState.starting(new CastleSpec(35, List.of(TYPES.spearman())), Side.BLUE));
        var force = new WorldState(map, castles).troops().add(TYPES.cavalry(), Side.RED, FRONT);
        var game = Orders.start(force.state());
        var before = model(game);
        var ref = before.roster().stack(FRONT).getFirst().reference();
        var original = PresumedStrengthPass.INSTANCE.analyze(before);
        var result = SingleStrikePass.INSTANCE.analyze(new ApproachQuery(before, FRONT, Set.of(ref),
                Orders.ENEMY, Set.of())).orElseThrow();
        var captured = result.branches().getFirst().position();
        var updated = PresumedStrengthPass.INSTANCE.analyze(captured);
        assertTrue(updated.score().castles() > original.score().castles());
        var contribution = updated.army().orElseThrow().overall().contributions().get(ref);
        assertEquals(Orders.ENEMY, contribution.fighter().origin());
        assertEquals(List.of(other), contribution.fighter().targets().stream().map(target -> target.castle()).toList());
        var actual = Orders.apply(game, Orders.to(Orders.ENEMY, force.id()));
        var actualScore = SideStrengthPass.INSTANCE.analyze(graph(actual, Side.RED)).score(Side.RED);
        assertEquals(actualScore, updated.score());
        var tired = captured.advance(ProjectionDelta.movement(List.of(new PlacedFighter(
                captured.roster().fighter(ref).orElseThrow().model().withRemainingMovement(0), Orders.ENEMY))));
        assertEquals(updated, PresumedStrengthPass.INSTANCE.analyze(tired));
        assertEquals(original, PresumedStrengthPass.INSTANCE.analyze(before));
    }

    @Test
    void aClosedRidgeAndAnOpenedPassChangeOnlyArmyContribution() {
        var target = new Cell(14, 10);
        var origin = new Cell(10, 10);
        var ridge = AssaultFixtures.mountains(target).terrain(origin, Terrain.PLAIN);
        var closed = AssaultFixtures.world(ridge, target).troops().add(TYPES.spearman(), Side.RED, origin);
        var blocked = PresumedStrengthPass.INSTANCE.analyze(model(Orders.start(closed.state())));
        for (int x = 11; x < 14; x++) {
            ridge.terrain(new Cell(x, 10), Terrain.PLAIN);
        }
        var open = AssaultFixtures.world(ridge, target).troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(open.state());
        var position = model(game);
        var estimate = PresumedStrengthPass.INSTANCE.analyze(position);
        assertEquals(0.0, blocked.score().army());
        assertEquals(3.0, estimate.score().army());
        assertEquals(blocked.score().castles(), estimate.score().castles());
        var ref = position.roster().stack(origin).getFirst().reference();
        var expected = AssaultFixtures.plan(game, Set.of(open.id()), target, AssaultQuery.Moment.FULL_TURN,
                Set.of()).time();
        assertEquals(expected, estimate.army().orElseThrow().overall().contributions().get(ref).time());
    }

    @Test
    void twoIdenticalPassengersUseSharedSeaRoutesAndKeepBothStableReferences() {
        var target = new Cell(12, 10);
        var berth = new Cell(5, 10);
        var map = AssaultFixtures.mountains(target);
        for (int x = 5; x < 12; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, target).troops().add(TYPES.ship(), Side.RED, berth);
        var a = ship.state().troops().add(TYPES.spearman(), Side.RED, berth);
        var b = a.state().troops().add(TYPES.spearman(), Side.RED, berth);
        var game = Orders.start(b.state());
        var position = model(game);
        var estimate = PresumedStrengthPass.INSTANCE.analyze(position);
        var measured = estimate.army().orElseThrow().overall().contributions();
        var expected = AssaultFixtures.plan(game, Set.of(a.id(), b.id()), target, AssaultQuery.Moment.FULL_TURN,
                Set.of()).best().orElseThrow();
        assertEquals(3, measured.size());
        position.roster().stack(berth).stream().filter(fighter -> fighter.model().type() == TYPES.spearman())
                .forEach(fighter -> assertEquals(expected.round(),
                        measured.get(fighter.reference()).time().orElseThrow()));
        var actual = AssaultFixtures.run(game, expected, 0, 0);
        assertEquals(Side.RED, actual.world().castles().at(target).owner());
        assertEquals(position, model(game));
    }

    @Test
    void eliminatedActorHasZeroStrengthAndStableReferencesRemainInTheConditionalPosition() {
        var force = Orders.world().troops().add(TYPES.knight(), Side.RED, FRONT);
        var position = model(Orders.start(force.state()));
        var local = position.roster().stack(FRONT).getFirst().model().id();
        var changed = position.advance(new ProjectionDelta(List.of(), Set.of(local),
                Map.of(Orders.HOME, new CastleChange(Side.BLUE, 0)), Set.of(), Set.of(), Set.of()));
        var result = PresumedStrengthPass.INSTANCE.analyze(changed);
        assertEquals(SideScore.ZERO, result.score());
        assertTrue(result.army().isEmpty());
        assertEquals(position.roster().identities(), changed.roster().identities());
        assertFalse(position.roster().fighter(local).isEmpty());
        assertTrue(changed.roster().fighter(local).isEmpty());
    }

    @Test
    void unobservedTaxAndRealNumbersRemainUnknownUnderPermutation() {
        var map = Orders.map().build();
        var first = variant(map, 30, false);
        var second = variant(map, 40, true);
        var a = model(first);
        var b = model(second);
        assertEquals(a, b);
        assertTrue(a.castles().get(Orders.HOME).tax().isEmpty());
        assertEquals(35, a.castles().get(Orders.HOME).estimatedTax());
        assertEquals(PresumedStrengthPass.INSTANCE.analyze(a), PresumedStrengthPass.INSTANCE.analyze(b));
    }

    private static GameState variant(WorldMap map, int tax, boolean reverse) {
        var home = CastleState.starting(new CastleSpec(tax, List.of(TYPES.spearman())), Side.RED);
        var world = new WorldState(map, Map.of(Orders.HOME, home,
                Orders.ENEMY, Orders.castles().get(Orders.ENEMY)));
        var observer = world.troops().add(TYPES.spearman(), Side.BLUE, new Cell(30, 30));
        var first = observer.state().troops().add(reverse ? TYPES.knight() : TYPES.cavalry(), Side.RED, FRONT);
        var second = first.state().troops().add(reverse ? TYPES.cavalry() : TYPES.knight(), Side.RED, FRONT);
        return Orders.start(second.state());
    }

    private static PresumedPosition model(GameState game) {
        return PresumedPosition.from(graph(game, Side.BLUE), Side.RED);
    }

    private static PositionGraph graph(GameState game, Side observer) {
        return new PositionGraph(new SessionPosition(game).forPlayer(observer));
    }
}
