package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.tactics.Tactics;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.HashMap;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.ENEMY;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Смена направления при переброске защитников и разделение задач между двумя отрядами. */
final class FrontsTest {
    private static final Cell WEST = new Cell(10, 28);
    private static final Cell EAST = ENEMY;
    private static final Cell READY = new Cell(28, 35);

    @Test
    void switchesOnlyWhenTheThreeArchersCanEnterBeforeTheAssault() {
        var world = opposing(17, false);
        assertEquals(EAST, first(add(world, Side.BLUE, WEST, TYPES.archer(), 3)).target());
        // От южной стены до отряда семь шагов. Лучникам хватает только на шесть.
        assertEquals(EAST, first(add(world, Side.BLUE, new Cell(28, 36), TYPES.archer(), 3)).target());
        assertEquals(WEST, first(add(world, Side.BLUE, READY, TYPES.archer(), 3)).target());
    }

    @Test
    void reachesTheEasternCastleBeforeTheReservesCanReact() {
        // Девять шагов и штурм расходуют все двадцать очков конницы.
        var world = add(opposing(18, false), Side.BLUE, READY, TYPES.archer(), 3);
        var game = Orders.start(world);
        var attack = plan(game, Set.of());
        assertEquals(EAST, attack.target());
        var waiting = Orders.apply(game, attack);
        assertTrue(view(waiting).inspection().ownOrders().getFirst().order().goal().awaiting());
    }

    @Test
    void waterCutsOffTheReserveEvenAtTheSameDistance() {
        var isolated = add(opposing(17, true), Side.BLUE, READY, TYPES.archer(), 3);
        assertEquals(EAST, first(isolated).target());
    }

    @Test
    void sendsTheOnlyFastCompanyEastAndLeavesTheWestToInfantry() {
        var blue = add(map(WEST, false), Side.BLUE, WEST, TYPES.spearman(), 1);
        var horse = blue.troops().add(TYPES.cavalry(), Side.RED, new Cell(19, 28));
        var foot = horse.state().troops().add(TYPES.heavyInfantry(), Side.RED, new Cell(8, 28));
        var game = Orders.start(foot.state());
        var attack = plan(game, Set.of());
        assertEquals(Orders.to(EAST, horse.id()), attack);
        var conquered = capture(game, attack);
        assertTrue(view(conquered).inspection().ownCastle(EAST).isPresent());
        var second = plan(conquered, attack.units());
        assertEquals(Orders.to(WEST, foot.id()), second);
        Orders.apply(conquered, second);
    }

    @Test
    void usesTheLocalForceForTheAttackAndSendsCavalryHome() {
        var town = new Cell(20, 3);
        var blue = add(map(town, false), Side.BLUE, EAST, TYPES.dragon(), 8);
        blue = add(blue, Side.BLUE, town, TYPES.spearman(), 1);
        blue = add(blue, Side.BLUE, new Cell(1, 1), TYPES.cavalry(), 1);
        var reserve = blue.troops().add(TYPES.cavalry(), Side.RED, new Cell(12, 4));
        var local = reserve.state().troops().add(TYPES.heavyInfantry(), Side.RED, new Cell(18, 5));
        var game = Orders.start(local.state());
        var first = plan(game, Set.of());
        assertEquals(Orders.to(town, local.id()), first);
        var after = capture(game, first);
        var help = plan(after, first.units());
        assertEquals(Orders.to(HOME, reserve.id()), help);
        Orders.apply(after, help);
    }

    private GameState capture(GameState game, FieldCommand.MoveTo move) {
        var next = Orders.apply(game, move);
        if (!view(next).inspection().ownOrders().isEmpty()) {
            next = Orders.apply(next, FieldCommand.Go.INSTANCE);
        }
        if (!view(next).canIssueOrders()) {
            next = Orders.apply(next, CastleCommand.Close.INSTANCE);
        }
        return next;
    }

    private WorldState map(Cell site, boolean water) {
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, site));
        if (water) {
            for (int x = 0; x < 64; x++) {
                map.terrain(new Cell(x, 32), Terrain.WATER);
            }
        }
        var castles = new HashMap<>(Orders.castles());
        castles.put(site, CastleState.starting(castles.get(EAST).spec(), Side.BLUE));
        return new WorldState(map.build(), castles);
    }

    private WorldState opposing(int row, boolean water) {
        var world = add(map(WEST, water), Side.BLUE, WEST, TYPES.archer(), 3);
        world = add(world, Side.BLUE, EAST, TYPES.archer(), 2);
        world = add(world, Side.RED, new Cell(WEST.x(), row), TYPES.cavalry(), 2);
        return add(world, Side.RED, new Cell(EAST.x(), row), TYPES.cavalry(), 2);
    }

    private WorldState add(WorldState world, Side side, Cell cell, UnitType type, int count) {
        var updated = world;
        for (int i = 0; i < count; i++) {
            updated = updated.troops().add(type, side, cell).state();
        }
        return updated;
    }

    private FieldCommand.MoveTo first(WorldState world) {
        var game = Orders.start(world);
        var move = plan(game, Set.of());
        Orders.apply(game, move);
        return move;
    }

    private FieldCommand.MoveTo plan(GameState game, Set<UnitId> busy) {
        var player = new PositionGraph(view(game));
        var ai = new Tactics(new DistanceAtlas(game.world().map(), 4), busy, player);
        var action = ai.analyze(player.facts()).orElseThrow();
        return assertInstanceOf(FieldCommand.MoveTo.class, action.command());
    }
}
