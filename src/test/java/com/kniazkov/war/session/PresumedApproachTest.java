package com.kniazkov.war.session;

import com.kniazkov.war.ai.approach.ApproachPass;
import com.kniazkov.war.ai.approach.ApproachQuery;
import com.kniazkov.war.ai.approach.PresumedApproach;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.projection.FighterKnowledge;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.projection.ProjectionDelta;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.PlacedFighter;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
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

/** Проверяет условный подход по реальным обычным приказам, без применения исхода боя. */
final class PresumedApproachTest {
    @Test
    void fieldAndCastleApproachesRetainIndividualPointsBeforeTheFinalAttack() {
        var origin = new Cell(24, 28);
        var target = new Cell(26, 28);
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, origin);
        var horse = foot.state().troops().add(TYPES.cavalry(), Side.RED, origin);
        var enemy = horse.state().troops().add(TYPES.archer(), Side.BLUE, target);
        var game = Orders.start(enemy.state());
        var position = model(game);
        var members = refs(position, origin);
        var field = approach(position, origin, members, target);
        assertEquals(Action.ATTACK, field.steps().getLast().action());
        var identities = matching(position, origin, foot.id(), horse.id());
        verifyCommands(game, field, identities);
        var castle = approach(position, origin, members, Orders.ENEMY);
        verifyCommands(game, castle, identities);
        assertEquals(position, model(game));
        assertEquals(Side.BLUE, castle.position().ownerAt(Orders.ENEMY).orElseThrow());
        assertEquals(Side.BLUE, field.position().ownerAt(target).orElseThrow());
    }

    @Test
    void adjacentAttackCostsTwoOnlyAndExhaustedOrUnselectedCannotAttack() {
        var target = new Cell(11, 10);
        var foot = Orders.world().troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        var enemy = foot.state().troops().add(TYPES.archer(), Side.BLUE, target);
        var position = model(Orders.start(enemy.state()));
        var fighter = position.roster().stack(Orders.FIELD).getFirst();
        var ref = fighter.reference();
        var ready = points(position, ref, 2);
        var result = approach(ready, Orders.FIELD, Set.of(ref), target);
        assertEquals(1, result.steps().size());
        assertEquals(0, result.steps().getFirst().remaining().get(ref));
        assertEquals(2, result.position().roster().fighter(ref).orElseThrow().model().remainingMovement());
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(points(position, ref, 1), Orders.FIELD,
                Set.of(ref), target, Set.of())).isEmpty());
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, Orders.FIELD,
                Set.of(ref), target, Set.of(ref))).isEmpty());
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, Orders.FIELD,
                Set.of(ref), new Cell(10, 11), Set.of())).isEmpty());
    }

    @Test
    void mountainsAndOneTurnLimitCannotInventAPath() {
        var origin = new Cell(6, 10);
        var target = new Cell(10, 10);
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(origin, Terrain.PLAIN)
                .terrain(target, Terrain.PLAIN);
        var foot = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.spearman(), Side.RED, origin);
        var enemy = foot.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var position = model(Orders.start(enemy.state()));
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, origin, refs(position, origin),
                target, Set.of())).isEmpty());
    }

    @Test
    void occupiedNarrowPassageAndPrivateMovementAreSeparateFromPublicReachability() {
        var origin = new Cell(10, 10);
        var block = new Cell(11, 10);
        var target = new Cell(12, 10);
        var map = AssaultFixtures.mountains(Orders.ENEMY).terrain(origin, Terrain.PLAIN)
                .terrain(block, Terrain.PLAIN).terrain(target, Terrain.PLAIN);
        var knight = AssaultFixtures.world(map, Orders.ENEMY).troops().add(TYPES.knight(), Side.RED, origin);
        var defender = knight.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var game = Orders.start(defender.state());
        var position = model(game);
        var original = approach(position, origin, refs(position, origin), target);
        var hidden = game.world().withBonuses(knight.id(), List.of(Bonus.FLIGHT, Bonus.COMMAND_4))
                .withRemainingMovement(knight.id(), 0);
        var changed = game.pickups().afterEvent(Side.RED, hidden, List.of());
        assertEquals(original, approach(model(changed), origin, refs(position, origin), target));
        var blocked = game.world();
        for (int i = 0; i < 8; i++) {
            blocked = blocked.troops().add(TYPES.spearman(), Side.RED, block).state();
        }
        var crowded = model(game.pickups().afterEvent(Side.RED, blocked, List.of()));
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(crowded, origin, refs(crowded, origin),
                target, Set.of())).isEmpty());
    }

    @Test
    void shipPreparationBoardingAndLandingReproduceOrdinaryCommands() {
        var target = new Cell(13, 10);
        var origin = new Cell(5, 10);
        var berth = new Cell(7, 10);
        var map = AssaultFixtures.mountains(target).terrain(origin, Terrain.PLAIN)
                .terrain(new Cell(12, 10), Terrain.PLAIN);
        for (int x = 6; x < 12; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var ship = AssaultFixtures.world(map, target).troops().add(TYPES.ship(), Side.RED, berth);
        var foot = ship.state().troops().add(TYPES.spearman(), Side.RED, origin);
        var game = Orders.start(foot.state());
        var position = model(game);
        var ref = refs(position, origin).iterator().next();
        var carrier = refs(position, berth).iterator().next();
        var result = approach(position, origin, Set.of(ref), target);
        assertTrue(result.carriers().contains(carrier));
        assertTrue(result.steps().stream().anyMatch(step -> step.action() == Action.BOARD));
        assertTrue(result.steps().stream().anyMatch(step -> step.action() == Action.LAND));
        verifyCommands(game, result, Map.of(ref, foot.id(), carrier, ship.id()));
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, origin, Set.of(ref),
                target, Set.of(carrier))).isEmpty());
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(points(position, carrier, 0), origin,
                Set.of(ref), target, Set.of())).isEmpty());
    }

    @Test
    void knightCanApproachWithGriffinButNotWithoutItsSupport() {
        var target = new Cell(14, 10);
        var origin = new Cell(10, 10);
        var map = AssaultFixtures.mountains(target);
        for (int x = 10; x < 14; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var griffin = AssaultFixtures.world(map, target).troops().add(TYPES.griffin(), Side.RED, origin);
        var knight = griffin.state().troops().add(TYPES.knight(), Side.RED, origin);
        var game = Orders.start(knight.state());
        var position = model(game);
        var ref = position.roster().stack(origin).stream().filter(fighter ->
                fighter.model().type().canCarryBonuses()).findFirst().orElseThrow().reference();
        var carrier = position.roster().stack(origin).stream().filter(fighter ->
                fighter.model().type().canFly()).findFirst().orElseThrow().reference();
        var result = approach(position, origin, Set.of(ref), target);
        assertTrue(result.carriers().contains(carrier));
        verifyCommands(game, result, Map.of(ref, knight.id(), carrier, griffin.id()));
        assertTrue(ApproachPass.INSTANCE.analyze(new ApproachQuery(position, origin, Set.of(ref),
                target, Set.of(carrier))).isEmpty());
    }

    private static PresumedPosition model(GameState game) {
        return PresumedPosition.from(new PositionGraph(new SessionPosition(game).forPlayer(Side.BLUE)), Side.RED);
    }

    private static Set<FighterRef> refs(PresumedPosition position, Cell cell) {
        return position.roster().stack(cell).stream().map(fighter -> fighter.reference())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static PresumedPosition points(PresumedPosition position, FighterRef ref, int value) {
        var fighter = position.roster().fighter(ref).orElseThrow();
        return position.advance(ProjectionDelta.movement(List.of(
                new PlacedFighter(fighter.model().withRemainingMovement(value), fighter.cell()))));
    }

    private static PresumedApproach approach(PresumedPosition position, Cell from, Set<FighterRef> refs, Cell target) {
        var query = new ApproachQuery(position, from, refs, target, Set.of());
        var result = ApproachPass.INSTANCE.analyze(query).orElseThrow();
        assertEquals(result, ApproachPass.INSTANCE.analyze(query).orElseThrow());
        assertEquals(position.roster().identities(), result.position().roster().identities());
        assertFalse(result.steps().isEmpty());
        assertEquals(result.position().site(target), result.battle().target().cell());
        return result;
    }

    private static Map<FighterRef, UnitId> matching(PresumedPosition position, Cell origin, UnitId foot, UnitId horse) {
        var result = new HashMap<FighterRef, UnitId>();
        position.roster().stack(origin).forEach(fighter -> result.put(fighter.reference(),
                fighter.model().type() == TYPES.spearman() ? foot : horse));
        return result;
    }

    private static void verifyCommands(GameState game, PresumedApproach approach, Map<FighterRef, UnitId> ids) {
        var current = game;
        var steps = approach.steps();
        for (var step : steps.subList(0, steps.size() - 1)) {
            var members = step.remaining().keySet().stream().map(ids::get)
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
            current = Orders.apply(current, new FieldCommand.MoveTo(members, step.to()));
            for (var entry : step.remaining().entrySet()) {
                var id = ids.get(entry.getKey());
                assertEquals(step.to(), current.world().troops().location(id).orElseThrow());
                assertEquals(entry.getValue(), current.world().unit(id).orElseThrow().remainingMovement());
            }
        }
        for (var entry : ids.entrySet()) {
            var fighter = approach.position().roster().fighter(entry.getKey()).orElseThrow();
            assertEquals(current.world().troops().location(entry.getValue()).orElseThrow(), fighter.cell());
            assertEquals(current.world().unit(entry.getValue()).orElseThrow().remainingMovement(),
                    fighter.model().remainingMovement());
            assertEquals(FighterKnowledge.UNKNOWN, fighter.knowledge());
        }
        var last = steps.getLast();
        last.remaining().forEach((ref, points) -> assertEquals(points + 2,
                approach.position().roster().fighter(ref).orElseThrow().model().remainingMovement()));
        var attackers = last.remaining().keySet().stream().map(ids::get)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        var ordered = Orders.apply(current, new FieldCommand.MoveTo(attackers, last.to()));
        if (ordered.world().snapshot().orders().orderOf(attackers.iterator().next()).isPresent()) {
            Orders.apply(ordered, FieldCommand.Go.INSTANCE);
        }
    }
}
