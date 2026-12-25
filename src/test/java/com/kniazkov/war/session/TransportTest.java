package com.kniazkov.war.session;

import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Continue;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.command.OrderGoal.Kind;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Рейсы с разными маршрутами на общей клетке. */
final class TransportTest {
    private static final Cell WATER = new Cell(11, 10);
    private static final Cell EAST = new Cell(12, 10);
    private static final Cell NORTH = new Cell(11, 9);

    @TempDir
    Path root;

    @Test
    void boardingAtZeroPointsJoinsFirstVoyageAfterReloadAndDebitsThePassenger() {
        var passenger = sea().troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var first = passenger.state().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var second = first.state().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var game = exhausted(second.state(), passenger.id(), first.id(), second.id());
        var board = Orders.apply(game, Orders.to(WATER, passenger.id()));
        assertEquals(Kind.BOARD, board.world().snapshot().orders().queue(Side.RED).getFirst().goal().kind());
        var one = Orders.apply(board, Orders.to(NORTH, second.id()));
        var both = Orders.apply(one, Orders.to(EAST, first.id()));
        var arrived = nextTurn(both);
        assertEquals(NORTH, arrived.world().troops().location(passenger.id()).orElseThrow());
        assertEquals(NORTH, arrived.world().troops().location(second.id()).orElseThrow());
        assertEquals(EAST, arrived.world().troops().location(first.id()).orElseThrow());
        assertEquals(9, arrived.world().unit(passenger.id()).orElseThrow().remainingMovement());
    }

    @Test
    void p042ReloadAfterBoardingPreservesFirstQueuedVoyage() throws IOException {
        var passenger = sea().troops().add(Orders.TYPES.spearman(), Side.RED, Orders.FIELD);
        var first = passenger.state().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var second = first.state().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var game = exhausted(second.state(), passenger.id(), first.id(), second.id());
        var board = Orders.apply(game, Orders.to(WATER, passenger.id()));
        var one = Orders.apply(board, Orders.to(NORTH, second.id()));
        var both = Orders.apply(one, Orders.to(EAST, first.id()));
        var red = Orders.advance(Orders.apply(Orders.apply(both, EndTurn.INSTANCE), Side.BLUE, EndTurn.INSTANCE));
        var boarded = Orders.apply(red, new Continue(passenger.id()));
        assertEquals(WATER, boarded.world().troops().location(passenger.id()).orElseThrow());
        assertEquals(Set.of(second.id(), passenger.id()),
                boarded.world().snapshot().orders().orderOf(passenger.id()).orElseThrow().members());
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(boarded);
            try (var queue = games.open(number, SaveFailure::exit)) {
                var loaded = queue.current().game();
                var arrived = Orders.apply(loaded, Go.INSTANCE);
                assertEquals(Orders.apply(boarded, Go.INSTANCE).snapshot(), arrived.snapshot());
                assertEquals(NORTH, arrived.world().troops().location(passenger.id()).orElseThrow());
                assertEquals(NORTH, arrived.world().troops().location(second.id()).orElseThrow());
                assertEquals(EAST, arrived.world().troops().location(first.id()).orElseThrow());
                assertEquals(9, arrived.world().unit(passenger.id()).orElseThrow().remainingMovement());
            }
        }
    }

    @Test
    void landingHasPriorityAndReleasesShipWithoutChargingItForLanding() {
        var ship = sea().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var passenger = ship.state().troops().add(Orders.TYPES.spearman(), Side.RED, WATER);
        var game = exhausted(passenger.state(), ship.id(), passenger.id());
        Orders.reject(game, Side.RED, new Dismiss(Set.of(ship.id())), RejectionReason.UNSUPPORTED);
        var voyage = Orders.apply(game, Orders.to(EAST, ship.id(), passenger.id()));
        var landing = Orders.apply(voyage, Orders.to(Orders.FIELD, passenger.id()));
        var result = nextTurn(landing);
        assertEquals(Orders.FIELD, result.world().troops().location(passenger.id()).orElseThrow());
        assertEquals(EAST, result.world().troops().location(ship.id()).orElseThrow());
        assertEquals(10, result.world().unit(passenger.id()).orElseThrow().remainingMovement());
        assertEquals(19, result.world().unit(ship.id()).orElseThrow().remainingMovement());
    }

    @Test
    void fullShoreKeepsLandingAndVoyageUntouched() {
        var ship = sea().troops().add(Orders.TYPES.ship(), Side.RED, WATER);
        var passenger = ship.state().troops().add(Orders.TYPES.spearman(), Side.RED, WATER);
        var world = passenger.state();
        for (int i = 0; i < 8; i++) {
            world = world.troops().add(Orders.TYPES.orc(), Side.RED, Orders.FIELD).state();
        }
        var game = exhausted(world, ship.id(), passenger.id());
        var voyage = Orders.apply(game, Orders.to(EAST, ship.id(), passenger.id()));
        var landing = Orders.apply(voyage, Orders.to(Orders.FIELD, passenger.id()));
        var blue = Orders.apply(landing, EndTurn.INSTANCE);
        var red = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        Orders.unchanged(red, Go.INSTANCE);
        assertEquals(2, red.world().snapshot().orders().queue().size());
    }

    private static WorldState sea() {
        var map = Orders.map().terrain(WATER, Terrain.WATER).terrain(NORTH, Terrain.WATER)
                .terrain(EAST, Terrain.WATER).build();
        return new WorldState(map, Orders.castles());
    }

    private static GameState exhausted(WorldState world, UnitId... ids) {
        var game = Orders.start(world);
        var updated = game.world();
        for (var id : ids) {
            updated = updated.withRemainingMovement(id, 0);
        }
        return game.pickups().afterEvent(Side.RED, updated, List.of());
    }

    private static GameState nextTurn(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        var red = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        return Orders.apply(red, Go.INSTANCE);
    }
}
