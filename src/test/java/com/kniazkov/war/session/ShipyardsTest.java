package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.command.CastleCommand.Close;
import com.kniazkov.war.core.command.CastleCommand.Production;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.PORT;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Заказ транспорта, выход из финансового тупика и согласование морского и сухопутного хода. */
final class ShipyardsTest {
    @Test
    void ordersOneShipAndReplacesTheAutomaticRepeatWithTroops() {
        var world = Strait.world();
        var game = Orders.start(world);
        var order = assertInstanceOf(Production.class, computer(game).next(view(game)));
        assertEquals(Optional.of(TYPES.ship()), order.product());
        var building = Orders.apply(game, order);
        assertEquals(EndTurn.INSTANCE, computer(building).next(view(building)));
        var launched = building.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var ready = building.pickups().afterEvent(Side.RED, launched.state(), List.of());
        var replace = assertInstanceOf(Production.class, computer(ready).next(view(ready)));
        assertEquals(Optional.of(TYPES.archer()), replace.product());
        Orders.apply(ready, replace);
    }

    @Test
    void skipsAClosedLakeAndUsesLandAcrossABridge() {
        var lake = Strait.channel(5, 12, 4).terrain(new Cell(8, 4), Terrain.MOUNTAINS);
        var isolated = Orders.start(Strait.world(lake));
        assertEquals(EndTurn.INSTANCE, computer(isolated).next(view(isolated)));
        var last = new Cell(6, 4);
        var bridge = Strait.channel(5, 6, 4).terrain(PORT, Terrain.RIVER).terrain(last, Terrain.RIVER)
                .bridge(PORT).bridge(last);
        var connected = Orders.start(Strait.world(bridge));
        var plan = assertInstanceOf(Production.class, computer(connected).next(view(connected)));
        assertEquals(Optional.of(TYPES.archer()), plan.product());
    }

    @Test
    void makesRoomForTheFirstShipInAFrozenBudget() {
        var frozen = frozen();
        var observer = view(frozen).inspection();
        assertTrue(observer.ownCastle(HOME).orElseThrow().productionBlocked());
        assertEquals(0, observer.gold());
        var ai = computer(frozen);
        var game = frozen;
        int released = 0;
        while (released < 20) {
            var change = assertInstanceOf(FieldCommand.Dismiss.class, ai.next(view(game)));
            released += change.units().size();
            game = Orders.apply(game, change);
        }
        assertEquals(20, released);
        assertEquals(TYPES.ship().salary(), game.world().economy().current(Side.RED).balance());
        assertFalse(view(game).inspection().ownCastle(HOME).orElseThrow().productionBlocked());
        var ship = assertInstanceOf(Production.class, ai.next(view(game)));
        assertEquals(Optional.of(TYPES.ship()), ship.product());
        Orders.apply(game, ship);
    }

    @Test
    void neverDismissesDefendersWhenTheSavingsCannotCoverTheShip() {
        var game = frozen();
        var threat = game.world().troops().add(TYPES.griffin(), Side.BLUE, new Cell(4, 6));
        var exposed = game.pickups().afterEvent(Side.RED, threat.state(), List.of());
        assertFalse(computer(exposed).next(view(exposed)) instanceof FieldCommand.Dismiss);
    }

    @Test
    void waitsForThePassengersAndResumesTheirApproachAfterReload() {
        var ship = Strait.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var force = ship.state().troops().add(TYPES.cavalry(), Side.RED, new Cell(2, 18));
        var game = Orders.start(force.state());
        var ai = computer(game);
        var setup = Orders.apply(game, ai.next(view(game)));
        var first = ai.next(view(setup));
        assertEquals(Orders.to(PORT, force.id()), first);
        var waiting = Orders.apply(setup, first);
        assertEquals(EndTurn.INSTANCE, ai.next(view(waiting)));
        var blue = Orders.apply(waiting, EndTurn.INSTANCE);
        var red = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        var resumed = computer(red);
        var approach = resumed.next(view(red));
        assertEquals(new FieldCommand.Continue(force.id()), approach);
        var atShore = Orders.apply(red, approach);
        var confirm = resumed.next(view(atShore));
        assertEquals(FieldCommand.Go.INSTANCE, confirm);
        var loaded = Orders.apply(atShore, confirm);
        assertEquals(Optional.of(PORT), loaded.world().troops().location(force.id()));
        assertEquals(Orders.to(Strait.BEACH, ship.id(), force.id()), resumed.next(view(loaded)));
    }

    private GameState frozen() {
        var other = new Cell(1, 10);
        var enemy = new Cell(45, 3);
        var map = Strait.channel(5, 12, 4).place(new MapObject(MapObject.Type.CASTLE, HOME))
                .place(new MapObject(MapObject.Type.CASTLE, enemy)).place(new MapObject(MapObject.Type.CASTLE, other));
        var yard = new CastleSpec(40, List.of(TYPES.archer(), TYPES.ship()));
        var second = new CastleSpec(40, List.of(TYPES.archer()));
        var initial = new WorldState(map.build(), Map.of(HOME, CastleState.starting(yard, Side.RED),
                enemy, Orders.castles().get(Orders.ENEMY), other, CastleState.neutral(second, 1)));
        var game = Orders.start(initial);
        var world = initial.withCastleOwner(other, Side.RED).economy().spend(Side.RED, 250);
        for (int i = 0; i < 41; i++) {
            world = world.troops().add(TYPES.archer(), Side.RED, i < 27 ? HOME : other).state();
        }
        var unpaid = world.economy().settle(Side.RED, new Random(11)).state();
        return Orders.apply(game.pickups().afterEvent(Side.RED, unpaid, List.of()), Close.INSTANCE);
    }

    private ComputerTurn computer(GameState game) {
        return new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
    }
}
