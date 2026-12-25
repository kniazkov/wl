package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Решения по открытому осмотру и исполнение реальных приказов сеансом. */
final class TacticsTest {
    private static final Cell NEAR = new Cell(13, 10);

    @Test
    void passesAnImpregnableNeutralForAnOpenCastle() {
        var world = garrison(neutral(), NEAR, TYPES.heavyInfantry(), 12);
        var red = world.troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var game = Orders.start(red.state());
        var move = plan(game).orElseThrow();
        assertEquals(Orders.to(ENEMY, red.id()), move);
        Orders.apply(game, move);
    }

    @Test
    void waitsWhenEveryAssaultIsHopeless() {
        var world = garrison(Orders.world(), ENEMY, TYPES.dragon(), 8);
        var red = world.troops().add(TYPES.spearman(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(red.state())).isEmpty());
    }

    @Test
    void interceptsAnExposedEnemyInTheField() {
        var world = garrison(Orders.world(), ENEMY, TYPES.dragon(), 8);
        var enemy = world.troops().add(TYPES.spearman(), Side.BLUE, NEAR);
        var red = enemy.state().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var game = Orders.start(red.state());
        var target = plan(game).orElseThrow();
        assertEquals(Orders.to(NEAR, red.id()), target);
        var close = Orders.apply(game, target);
        var next = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var go = next.next(new SessionPosition(close).forPlayer(Side.RED));
        assertEquals(FieldCommand.Go.INSTANCE, go);
        Orders.apply(close, go);
    }

    @Test
    void sendsTheGriffinAndItsRiderAcrossWaterWithoutStrandingTheInfantry() {
        var map = Orders.map();
        for (int y = 0; y < 64; y++) {
            map.terrain(new Cell(12, y), Terrain.WATER);
        }
        var world = new WorldState(map.build(), Orders.castles());
        var foot = world.troops().add(TYPES.heavyInfantry(), Side.RED, FIELD);
        var wing = foot.state().troops().add(TYPES.griffin(), Side.RED, FIELD);
        var rider = wing.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var game = Orders.start(rider.state());
        var command = plan(game).orElseThrow();
        assertEquals(Orders.to(ENEMY, wing.id(), rider.id()), command);
        var after = Orders.apply(game, command);
        assertEquals(Optional.of(FIELD), after.world().troops().location(foot.id()));
        assertTrue(after.world().troops().location(wing.id()).orElseThrow().x() > 12);
    }

    @Test
    void defendingAnEmptyCastleCanOutweighAPossibleRaid() {
        var enemy = Orders.world().troops().add(TYPES.cavalry(), Side.BLUE, new Cell(12, 4));
        var first = enemy.state().troops().add(TYPES.archer(), Side.RED, new Cell(0, 0));
        var second = first.state().troops().add(TYPES.archer(), Side.RED, new Cell(0, 0));
        var game = Orders.start(second.state());
        var move = plan(game).orElseThrow();
        assertEquals(Orders.to(HOME, first.id(), second.id()), move);
        Orders.apply(game, move);
    }

    @Test
    void leavesAGuardEvenWhenThePresentDefendersCannotLose() {
        var enemy = Orders.world().troops().add(TYPES.spearman(), Side.BLUE, new Cell(6, 4));
        var guard = enemy.state().troops().add(TYPES.dragon(), Side.RED, HOME);
        var recruit = guard.state().troops().add(TYPES.cavalry(), Side.RED, HOME);
        var game = Orders.start(recruit.state());
        var move = assertInstanceOf(FieldCommand.MoveTo.class, plan(game).orElseThrow());
        assertEquals(Set.of(recruit.id()), move.units());
        Orders.apply(game, move);
    }

    @Test
    void neverPeelsOffAFlyingWingJustToJoinAnotherFieldGroup() {
        var world = garrison(Orders.world(), ENEMY, TYPES.dragon(), 16);
        for (var site : List.of(FIELD, new Cell(13, 10))) {
            for (int i = 0; i < 3; i++) {
                world = world.troops().add(TYPES.archer(), Side.RED, site).state();
            }
            for (int i = 0; i < 2; i++) {
                world = world.troops().add(TYPES.pegasus(), Side.RED, site).state();
            }
        }
        assertTrue(plan(Orders.start(world)).isEmpty());
    }

    @Test
    void considersTwoWavesOnlyIfBothCanReachTheWall() {
        var town = garrison(neutral(), NEAR, TYPES.spearman(), 4);
        var world = garrison(town, ENEMY, TYPES.dragon(), 8);
        var first = world.troops().add(TYPES.cavalry(), Side.RED, FIELD);
        assertTrue(plan(Orders.start(first.state())).isEmpty());
        var second = first.state().troops().add(TYPES.cavalry(), Side.RED, new Cell(8, 10));
        var game = Orders.start(second.state());
        var command = plan(game).orElseThrow();
        assertEquals(Orders.to(NEAR, first.id()), command);
        var waiting = Orders.apply(game, command);
        var next = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        assertEquals(FieldCommand.Go.INSTANCE, next.next(new SessionPosition(waiting).forPlayer(Side.RED)));
        var late = game.world().withRemainingMovement(second.id(), 2);
        var revised = game.pickups().afterEvent(Side.RED, late, List.of());
        assertEquals(Orders.to(new Cell(8, 10), first.id()), plan(revised).orElseThrow());
    }

    @Test
    void cancelsAtTheGateWhenTheDefenseHasChanged() {
        var red = Orders.world().troops().add(TYPES.griffin(), Side.RED, new Cell(25, 25));
        var game = Orders.start(red.state());
        var waiting = Orders.apply(game, Orders.to(ENEMY, red.id()));
        var wall = garrison(waiting.world(), ENEMY, TYPES.dragon(), 8);
        var changed = waiting.pickups().afterEvent(Side.RED, wall, List.of());
        var next = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var command = next.next(new SessionPosition(changed).forPlayer(Side.RED));
        assertEquals(new CancelOrder(Set.of(red.id())), command);
        Orders.apply(changed, command);
    }

    @Test
    void hiddenEnemyBonusesDoNotChangeTheDecision() {
        var enemy = Orders.world().troops().add(TYPES.knight(), Side.BLUE, ENEMY);
        var red = enemy.state().troops().add(TYPES.cavalry(), Side.RED, FIELD);
        var secret = red.state().withBonuses(enemy.id(), List.of(Bonus.COMMAND_4, Bonus.DEFENSE_5));
        assertEquals(Optional.of(Orders.to(ENEMY, red.id())), plan(Orders.start(red.state())));
        assertEquals(plan(Orders.start(red.state())), plan(Orders.start(secret)));
    }

    @Test
    void skipsBlockedProductionAfterDesertion() {
        var initial = Orders.world();
        var game = Orders.start(initial);
        var unpaid = garrison(initial, HOME, TYPES.dragon(), 16);
        var world = unpaid.economy().settle(Side.RED, new Random(11)).state();
        var blocked = game.pickups().afterEvent(Side.RED, world, List.of());
        var position = new SessionPosition(blocked).forPlayer(Side.RED);
        assertTrue(position.inspection().ownCastle(HOME).orElseThrow().productionBlocked());
        var next = new ComputerTurn(new DistanceAtlas(world.map(), 4));
        var march = assertInstanceOf(FieldCommand.MoveTo.class, next.next(position));
        assertEquals(ENEMY, march.target());
        Orders.apply(blocked, march);
    }

    private Optional<Command> plan(GameState game) {
        var view = new SessionPosition(game).forPlayer(Side.RED).inspection();
        return new Tactics(new DistanceAtlas(view.map(), 4), Set.of()).analyze(view).map(Tactics.Action::command);
    }

    private WorldState neutral() {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, NEAR));
        var castles = new HashMap<>(Orders.castles());
        castles.put(NEAR, CastleState.neutral(castles.get(HOME).spec(), 1));
        return new WorldState(map.build(), castles);
    }

    private WorldState garrison(WorldState world, Cell site, UnitType type, int size) {
        var result = world;
        var owner = world.castles().at(site).owner();
        for (int i = 0; i < size; i++) {
            result = result.troops().add(type, owner, site).state();
        }
        return result;
    }
}
