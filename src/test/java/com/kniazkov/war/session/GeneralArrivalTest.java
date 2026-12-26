package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.ArrivalPass;
import com.kniazkov.war.ai.ferry.ArrivalPlan;
import com.kniazkov.war.ai.ferry.ArrivalQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.ruins.GoldReward;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P07: небоевое прибытие по общим перевозкам, без ослабления контракта P09. */
final class GeneralArrivalTest {
    private static final Cell WEST = new Cell(5, 10);
    private static final Cell BERTH = new Cell(6, 10);
    private static final Cell EAST = new Cell(10, 10);
    private static final Cell WATER_GOAL = new Cell(9, 10);

    @Test
    void twoPassengersCrossWaterAndArriveOnFreeOppositeBank() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var a = ship.state().troops().add(TYPES.spearman(), Side.RED, WEST);
        var b = a.state().troops().add(TYPES.archer(), Side.RED, WEST);
        var game = Orders.start(b.state());
        var before = game.snapshot();
        var group = Set.of(a.id(), b.id());
        var plan = immediate(game, WEST, group, EAST, Set.of());
        assertTrue(plan.carriers().contains(ship.id()));
        assertTrue(plan.steps().stream().anyMatch(step -> step.action() == Action.BOARD));
        assertTrue(plan.steps().stream().anyMatch(step -> step.action() == Action.LAND));
        var after = execute(game, plan);
        assertEquals(group, Set.copyOf(after.world().troops().stackAt(EAST).orElseThrow().members()));
        assertFalse(after.world().troops().location(ship.id()).orElseThrow().equals(EAST));
        assertEquals(before, game.snapshot());
        assertEquals(plan, immediate(game, WEST, group, EAST, Set.of()));
        assertTrue(plans(game, WEST, group, EAST, Set.of(ship.id())).isEmpty());
    }

    @Test
    void passengersAndShipCanReachWaterAndLaterLandWithoutRefreshingPoints() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var a = ship.state().troops().add(TYPES.spearman(), Side.RED, WEST);
        var game = Orders.start(a.state());
        var plan = immediate(game, WEST, Set.of(a.id()), WATER_GOAL, Set.of());
        var after = execute(game, plan);
        assertEquals(Set.of(ship.id(), a.id()), plan.arrived());
        assertTrue(plan.carriers().contains(ship.id()));
        var land = immediate(after, WATER_GOAL, Set.of(a.id()), EAST, Set.of());
        assertTrue(land.carriers().contains(ship.id()));
        assertEquals(Action.LAND, land.steps().getLast().action());
        var landed = execute(after, land);
        assertEquals(EAST, landed.world().troops().location(a.id()).orElseThrow());
        assertEquals(after.world().unit(a.id()).orElseThrow().remainingMovement() - 2,
                landed.world().unit(a.id()).orElseThrow().remainingMovement());
        assertTrue(plans(after, WATER_GOAL, Set.of(a.id()), EAST, Set.of(ship.id())).isEmpty());
        assertTrue(plans(after, WATER_GOAL, Set.of(ship.id()), Orders.HOME, Set.of()).isEmpty());
        var directShip = immediate(landed, WATER_GOAL, Set.of(ship.id()), BERTH, Set.of());
        assertEquals(BERTH, execute(landed, directShip).world().troops().location(ship.id()).orElseThrow());
    }

    @Test
    void knightReachesFieldByChangingToFreshGriffinInSameTurn() {
        var start = new Cell(1, 10);
        var meeting = new Cell(9, 10);
        var target = new Cell(17, 10);
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        var world = AssaultFixtures.world(map, Orders.ENEMY);
        var first = world.troops().add(TYPES.griffin(), Side.RED, start);
        var knight = first.state().troops().add(TYPES.knight(), Side.RED, start);
        var second = knight.state().troops().add(TYPES.griffin(), Side.RED, meeting);
        // 16 очков грифона позволяют пройти 8 клеток гор. Новый носитель
        // продолжает перелёт, но очки самого рыцаря не восстанавливаются.
        var game = Orders.start(second.state());
        var plan = immediate(game, start, Set.of(knight.id()), target, Set.of());
        assertTrue(plan.carriers().containsAll(Set.of(first.id(), second.id())));
        var after = execute(game, plan);
        assertEquals(target, after.world().troops().location(knight.id()).orElseThrow());
        assertEquals(0, after.world().unit(knight.id()).orElseThrow().remainingMovement());
        assertEquals(meeting, after.world().troops().location(first.id()).orElseThrow());
        assertTrue(plans(game, start, Set.of(knight.id()), target, Set.of(second.id())).stream()
                .noneMatch(item -> item.round() == 0));
    }

    @Test
    void noArrivalIntoHostileOrFullFieldAndCurrentMomentKeepsSpentPoints() {
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var a = ship.state().troops().add(TYPES.spearman(), Side.RED, BERTH);
        var game = Orders.start(a.state());
        var changed = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(a.id(), 0), List.of());
        assertTrue(plans(changed, BERTH, Set.of(a.id()), EAST, Set.of()).stream().noneMatch(item -> item.round() == 0));
        var full = a.state();
        for (int i = 0; i < 8; i++) {
            full = full.troops().add(TYPES.spearman(), Side.RED, EAST).state();
        }
        assertTrue(plans(Orders.start(full), BERTH, Set.of(a.id()), EAST, Set.of()).isEmpty());
        var enemy = a.state().troops().add(TYPES.spearman(), Side.BLUE, EAST);
        assertTrue(plans(Orders.start(enemy.state()), BERTH, Set.of(a.id()), EAST, Set.of()).isEmpty());
    }

    @Test
    void guardedRuinsAreNotAnArrivalAndHiddenAttributesDoNotChangeModelPlans() {
        var map = Orders.map().place(new MapObject(MapObject.Type.RUINS, EAST)).build();
        var world = new WorldState(map, Orders.castles(), Map.of(EAST, new RuinsSpec(TYPES.dragon(),
                new GoldReward(2700))));
        var hero = world.troops().add(TYPES.knight(), Side.RED, WEST);
        assertTrue(plans(Orders.start(hero.state()), WEST, Set.of(hero.id()), EAST, Set.of()).isEmpty());
        var ship = strait().troops().add(TYPES.ship(), Side.RED, BERTH);
        var a = ship.state().troops().add(TYPES.knight(), Side.RED, WEST);
        var game = Orders.start(a.state());
        var model = StrikeSeriesTest.model(game);
        var ref = model.roster().stack(WEST).getFirst().reference();
        var members = Set.of(model.roster().local(ref).orElseThrow());
        var initial = ArrivalPass.INSTANCE.analyze(new ArrivalQuery(model.inspection(), WEST, members, EAST,
                Moment.CURRENT, Set.of()));
        var privateWorld = game.world().withBonuses(a.id(), List.of(Bonus.FLIGHT))
                .withRemainingMovement(a.id(), 1).withRemainingMovement(ship.id(), 0);
        var modified = StrikeSeriesTest.model(game.pickups().afterEvent(Side.RED, privateWorld, List.of()));
        var after = ArrivalPass.INSTANCE.analyze(new ArrivalQuery(modified.inspection(), WEST, members, EAST,
                Moment.CURRENT, Set.of()));
        assertFalse(initial.isEmpty());
        assertEquals(initial, after);
    }

    private static WorldState strait() {
        var map = AssaultFixtures.mountains(Orders.ENEMY);
        map.terrain(WEST, Terrain.PLAIN).terrain(EAST, Terrain.PLAIN);
        for (int x = BERTH.x(); x <= WATER_GOAL.x(); x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        return AssaultFixtures.world(map, Orders.ENEMY);
    }

    private static List<ArrivalPlan> plans(GameState game, Cell from, Set<UnitId> members, Cell target,
                                           Set<UnitId> excluded) {
        return ArrivalPass.INSTANCE.analyze(new ArrivalQuery(Strait.view(game).inspection(), from, members, target,
                Moment.CURRENT, excluded));
    }

    private static ArrivalPlan immediate(GameState game, Cell from, Set<UnitId> members, Cell target,
                                         Set<UnitId> excluded) {
        return plans(game, from, members, target, excluded).stream().filter(plan -> plan.round() == 0)
                .findFirst().orElseThrow();
    }

    private static GameState execute(GameState game, ArrivalPlan plan) {
        var actual = game;
        for (var step : plan.steps()) {
            assertEquals(0, step.round());
            assertTrue(step.action() != Action.ATTACK && step.action() != Action.EXPLORE);
            actual = AssaultFixtures.execute(actual, step);
        }
        return actual;
    }
}
