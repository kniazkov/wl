package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Перевал между фиолетовой колонной и оранжевым замком. */
final class PassageTest {
    private static final Cell PASS = new Cell(24, 28);
    private static final Cell FRONT = new Cell(21, 28);

    @Test
    void clearsThePassAndReconsidersTheCastleAfterTheBattle() {
        var world = add(ridge(38), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var game = start(add(world, FRONT, Side.VIOLET, TYPES.cavalry(), 4));
        var turn = new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
        var first = turn.next(new SessionPosition(game).forPlayer(Side.VIOLET));
        for (int i = 0; i < 4 && first instanceof CastleCommand; i++) {
            game = Orders.apply(game, Side.VIOLET, first);
            first = turn.next(new SessionPosition(game).forPlayer(Side.VIOLET));
        }
        var march = assertInstanceOf(FieldCommand.MoveTo.class, first);
        assertEquals(PASS, march.target());
        var waiting = Orders.apply(game, Side.VIOLET, march);
        var attack = turn.next(new SessionPosition(waiting).forPlayer(Side.VIOLET));
        assertEquals(FieldCommand.Go.INSTANCE, attack);
        var clear = Orders.apply(waiting, Side.VIOLET, attack);
        for (var id : march.units()) {
            assertEquals(Optional.of(PASS), clear.world().troops().location(id));
        }
        var onward = turn.next(new SessionPosition(clear).forPlayer(Side.VIOLET));
        assertEquals(new FieldCommand.MoveTo(march.units(), ENEMY), onward);
        var walls = Orders.apply(clear, Side.VIOLET, onward);
        var siege = turn.next(new SessionPosition(walls).forPlayer(Side.VIOLET));
        assertEquals(FieldCommand.Go.INSTANCE, siege);
        var captured = Orders.apply(walls, Side.VIOLET, siege);
        assertEquals(Side.VIOLET, captured.world().castles().at(ENEMY).owner());
    }

    @Test
    void startsTowardsThePassBeforeItComesIntoRange() {
        var world = add(ridge(46), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var game = start(add(world, new Cell(9, 28), Side.VIOLET, TYPES.cavalry(), 4));
        assertEquals(PASS, assertInstanceOf(FieldCommand.MoveTo.class, plan(game)).target());
    }

    @Test
    void goesAroundAnUnbeatableBlockade() {
        var world = add(ridge(38), PASS, Side.ORANGE, TYPES.dragon(), 8);
        var game = start(add(world, FRONT, Side.VIOLET, TYPES.cavalry(), 4));
        assertEquals(ENEMY, assertInstanceOf(FieldCommand.MoveTo.class, plan(game)).target());
    }

    @Test
    void ignoresTheBlockerIfBothRoutesReachTheCastleThisTurn() {
        var world = add(ridge(31), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var game = start(add(world, FRONT, Side.VIOLET, TYPES.cavalry(), 4));
        assertEquals(ENEMY, assertInstanceOf(FieldCommand.MoveTo.class, plan(game)).target());
    }

    @Test
    void fliesOverTheRidgeInsteadOfFightingForThePass() {
        var world = add(ridge(38), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var game = start(add(world, FRONT, Side.VIOLET, TYPES.griffin(), 4));
        assertEquals(ENEMY, assertInstanceOf(FieldCommand.MoveTo.class, plan(game)).target());
    }

    @Test
    void aSecondCompanyFollowsTheVictorsThroughTheOnlyOpening() {
        var world = add(ridge(63), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var vanguard = add(world, FRONT, Side.VIOLET, TYPES.cavalry(), 4);
        var rear = new Cell(18, 28);
        var game = start(add(vanguard, rear, Side.VIOLET, TYPES.cavalry(), 3));
        var march = assertInstanceOf(FieldCommand.MoveTo.class, plan(game));
        assertEquals(PASS, march.target());
        var waiting = Orders.apply(game, Side.VIOLET, march);
        var clear = Orders.apply(waiting, Side.VIOLET, FieldCommand.Go.INSTANCE);
        var player = new PositionGraph(new SessionPosition(clear).forPlayer(Side.VIOLET));
        var tactics = new Tactics(new DistanceAtlas(clear.world().map(), 4), march.units(), player);
        var next = tactics.analyze(player.facts()).orElseThrow().command();
        var follow = assertInstanceOf(FieldCommand.MoveTo.class, next);
        assertEquals(ENEMY, follow.target());
        var reached = Orders.apply(clear, Side.VIOLET, follow);
        for (var id : follow.units()) {
            assertTrue(reached.world().troops().location(id).orElseThrow().x() > PASS.x());
        }
    }

    @Test
    void redirectsAnExistingOrderBeforeTheDetour() {
        var world = add(ridge(38), PASS, Side.ORANGE, TYPES.spearman(), 1);
        var game = start(add(world, new Cell(7, 20), Side.VIOLET, TYPES.cavalry(), 4));
        var units = assertInstanceOf(FieldCommand.MoveTo.class, plan(game)).units();
        var detour = Orders.apply(game, Side.VIOLET, new FieldCommand.MoveTo(units, ENEMY));
        var orange = Orders.advance(Orders.apply(detour, Side.VIOLET, EndTurn.INSTANCE));
        var next = Orders.advance(Orders.apply(orange, Side.ORANGE, EndTurn.INSTANCE));
        var before = new SessionPosition(next).forPlayer(Side.VIOLET).inspection().ownOrders().getFirst();
        assertEquals(ENEMY, before.order().destination());
        var changed = plan(next);
        assertEquals(new FieldCommand.MoveTo(units, PASS), changed);
        Orders.apply(next, Side.VIOLET, changed);
    }

    private Command plan(GameState game) {
        var player = new PositionGraph(new SessionPosition(game).forPlayer(Side.VIOLET));
        return new Tactics(new DistanceAtlas(game.world().map(), 4), Set.of(), player)
                .analyze(player.facts()).orElseThrow().command();
    }

    private WorldState ridge(int end) {
        var map = Orders.map();
        for (int y = 0; y <= end; y++) {
            map.terrain(new Cell(PASS.x(), y), y == PASS.y() ? Terrain.HILLS : Terrain.MOUNTAINS);
        }
        var spec = Orders.castles().get(HOME).spec();
        return new WorldState(map.build(), Map.of(HOME, CastleState.starting(spec, Side.VIOLET),
                ENEMY, CastleState.starting(spec, Side.ORANGE)));
    }

    private WorldState add(WorldState world, Cell site, Side side, UnitType type, int count) {
        var current = world;
        for (int i = 0; i < count; i++) {
            current = current.troops().add(type, side, site).state();
        }
        return current;
    }

    private GameState start(WorldState world) {
        var funded = world.economy().credit(Side.ORANGE, 2000).economy().credit(Side.VIOLET, 2000);
        var first = Orders.advance(GameState.start(funded, Optional.empty(), 17));
        return Orders.advance(Orders.apply(first, Side.ORANGE, EndTurn.INSTANCE));
    }
}
