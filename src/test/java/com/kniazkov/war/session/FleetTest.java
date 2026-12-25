package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.tactics.Fleet;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.BEACH;
import static com.kniazkov.war.session.Strait.PORT;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Рейсы выполняются обычными командами с восстановлением позиции после каждого перехода. */
final class FleetTest {
    @Test
    void returnsEmptyLoadsSailsAndLandsWithoutChargingTheShipTwice() {
        var foot = Strait.world().troops().add(TYPES.cavalry(), Side.RED, HOME);
        var ship = foot.state().troops().add(TYPES.ship(), Side.RED, BEACH);
        var game = Orders.start(ship.state());
        var fleet = fleet(game);
        var returned = apply(game, fleet, Orders.to(PORT, ship.id()));
        var loaded = apply(returned, fleet, Orders.to(PORT, foot.id()));
        var arrived = apply(loaded, fleet, Orders.to(BEACH, ship.id(), foot.id()));
        var landing = assertInstanceOf(FieldCommand.MoveTo.class, next(fleet, arrived));
        assertEquals(Set.of(foot.id()), landing.units());
        assertEquals(13, landing.target().x());
        var after = Orders.apply(arrived, landing);
        assertEquals(Optional.of(BEACH), after.world().troops().location(ship.id()));
        assertEquals(6, after.world().unit(ship.id()).orElseThrow().remainingMovement());
        assertEquals(9, after.world().unit(foot.id()).orElseThrow().remainingMovement());
        assertTrue(fleet.next(view(after).inspection(), Set.of()).isEmpty());
    }

    @Test
    void neverLoadsMoreThanSevenOrBorrowsCommittedTroops() {
        var ship = Strait.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var world = ship.state();
        var reserved = new HashSet<UnitId>();
        for (int i = 0; i < 10; i++) {
            var foot = world.troops().add(TYPES.heavyInfantry(), Side.RED, HOME);
            world = foot.state();
            if (i < 2) {
                reserved.add(foot.id());
            }
        }
        var game = Orders.start(world);
        var command = fleet(game).next(view(game).inspection(), reserved).orElseThrow();
        var board = assertInstanceOf(FieldCommand.MoveTo.class, command);
        assertEquals(PORT, board.target());
        assertEquals(7, board.units().size());
        assertTrue(board.units().stream().noneMatch(reserved::contains));
        Orders.apply(game, board);
    }

    @Test
    void waitsForLandingPointsAfterReload() {
        var ship = Strait.world().troops().add(TYPES.ship(), Side.RED, BEACH);
        var passenger = ship.state().troops().add(TYPES.catapult(), Side.RED, BEACH);
        var game = Orders.start(passenger.state());
        var spent = game.world().withRemainingMovement(passenger.id(), 1);
        var waiting = game.pickups().afterEvent(Side.RED, spent, List.of());
        assertTrue(fleet(waiting).next(view(waiting).inspection(), Set.of()).isEmpty());
        var blue = Orders.apply(waiting, EndTurn.INSTANCE);
        var refreshed = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        var command = assertInstanceOf(FieldCommand.MoveTo.class, next(fleet(refreshed), refreshed));
        assertEquals(Set.of(passenger.id()), command.units());
        assertEquals(13, command.target().x());
        Orders.apply(refreshed, command);
    }

    @Test
    void aBlockedChannelDoesNotProduceAnImpossibleVoyage() {
        var ship = Strait.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var foot = ship.state().troops().add(TYPES.archer(), Side.RED, HOME);
        var enemy = foot.state().troops().add(TYPES.ship(), Side.BLUE, new Cell(8, 4));
        var game = Orders.start(enemy.state());
        assertTrue(fleet(game).next(view(game).inspection(), Set.of()).isEmpty());
    }

    @Test
    void changesShipsTwiceAndCoversSixtyCellsInOneTurn() {
        var first = new Cell(1, 10);
        var second = new Cell(21, 10);
        var third = new Cell(41, 10);
        var goal = new Cell(61, 10);
        var ship = relayWorld().troops().add(TYPES.ship(), Side.RED, first);
        var middle = ship.state().troops().add(TYPES.ship(), Side.RED, second);
        var last = middle.state().troops().add(TYPES.ship(), Side.RED, third);
        var world = last.state();
        var cargo = new HashSet<UnitId>();
        for (int i = 0; i < 6; i++) {
            var passenger = world.troops().add(TYPES.spearman(), Side.RED, first);
            world = passenger.state();
            cargo.add(passenger.id());
        }
        var game = Orders.start(world);
        var fleet = fleet(game);
        var atSecond = leg(fleet, game, cargo, ship.id(), second);
        var atThird = leg(fleet, atSecond, cargo, middle.id(), third);
        var arrived = leg(fleet, atThird, cargo, last.id(), goal);
        assertTrue(fleet.next(view(arrived).inspection(), Set.of()).isEmpty());
        assertEquals(Optional.of(second), arrived.world().troops().location(ship.id()));
        assertEquals(Optional.of(third), arrived.world().troops().location(middle.id()));
        for (var id : cargo) {
            assertEquals(Optional.of(goal), arrived.world().troops().location(id));
            assertEquals(0, arrived.world().unit(id).orElseThrow().remainingMovement());
        }
    }

    @Test
    void aFullLoadCannotMeetASecondShipInANarrowChannel() {
        var ship = Strait.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var other = ship.state().troops().add(TYPES.ship(), Side.RED, new Cell(8, 4));
        var atlas = new DistanceAtlas(other.state().map(), 2);
        var view = view(Orders.start(other.state())).inspection();
        assertTrue(atlas.ferry(view, PORT, 7).to(Strait.CITY).isEmpty());
        assertFalse(atlas.ferry(view, PORT, 6).to(Strait.CITY).isEmpty());
    }

    @Test
    void leavesASeatForTheShipInTheChannelBeforeBoarding() {
        var carrier = Strait.world().troops().add(TYPES.ship(), Side.RED, PORT);
        var other = carrier.state().troops().add(TYPES.ship(), Side.RED, new Cell(8, 4));
        var world = other.state();
        for (int i = 0; i < 7; i++) {
            world = world.troops().add(TYPES.cavalry(), Side.RED, HOME).state();
        }
        var game = Orders.start(world);
        var troop = assertInstanceOf(FieldCommand.MoveTo.class, next(fleet(game), game));
        assertEquals(6, troop.units().size());
        assertEquals(PORT, troop.target());
        Orders.apply(game, troop);
    }

    private WorldState relayWorld() {
        var home = new Cell(0, 3);
        var enemy = new Cell(62, 10);
        var map = Strait.channel(1, 61, 10).place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy));
        return new WorldState(map.build(), Map.of(home, Orders.castles().get(HOME),
                enemy, Orders.castles().get(Orders.ENEMY)));
    }

    private GameState leg(Fleet fleet, GameState game, Set<UnitId> passengers, UnitId ship, Cell target) {
        var ids = new HashSet<>(passengers);
        ids.add(ship);
        return apply(game, fleet, new FieldCommand.MoveTo(ids, target));
    }

    private Fleet fleet(GameState game) {
        return new Fleet(new DistanceAtlas(game.world().map(), 4));
    }

    private Command next(Fleet fleet, GameState game) {
        return fleet.next(view(game).inspection(), Set.of()).orElseThrow();
    }

    private GameState apply(GameState game, Fleet fleet, Command expected) {
        var command = next(fleet, game);
        assertEquals(expected, command);
        return Orders.apply(game, command);
    }
}
