package com.kniazkov.war.session;

import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.MessageView;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Зритель не занимает игровое место и не получает прав цвета, за которым следит. */
final class SpectatorTest {
    @Test
    void allEightColorsAreAssessedAndPlayInTheirNormalOrder() {
        var builder = new WorldMapBuilder(64);
        var towns = new HashMap<Cell, CastleState>();
        var spec = Orders.castles().get(Orders.HOME).spec();
        for (var side : Side.values()) {
            var cell = new Cell(3 + 6 * side.ordinal(), 5);
            builder.place(new MapObject(MapObject.Type.CASTLE, cell));
            towns.put(cell, CastleState.starting(spec, side));
        }
        var game = GameState.start(new WorldState(builder.build(), towns), Optional.empty(), 12);
        for (var side : Side.values()) {
            game = game.settle(side);
        }
        game = game.refreshMovement();
        for (var side : Side.values()) {
            assertEquals(side, game.turn().side().orElseThrow());
            game = game.finishAssessment(side);
        }
        for (var side : Side.values()) {
            var position = new SessionPosition(game);
            assertTrue(position.forPlayer(side).canIssueOrders());
            assertEquals(side, position.screen().key().observer());
            assertFalse(position.screen().canIssueOrders());
            assertTrue(position.screen().pendingDecision().isEmpty());
            assertTrue(game.snapshot().observing());
            game = Orders.apply(game, side, EndTurn.INSTANCE);
        }
        assertEquals(TurnPhase.PRODUCTION, game.turn().phase());
        assertEquals(2, Orders.advance(game).turn().round());
    }

    @Test
    void onlyTheCurrentSpectatorCanCloseObservation() {
        var session = new GameSession(Orders.advance(GameState.start(Orders.world(), Optional.empty(), 12)));
        var initial = session.current();
        var key = initial.screen().key();
        var red = initial.key(Side.RED);
        assertNotEquals(red, key);
        var stale = Optional.of(new CommandResult.Rejected(RejectionReason.STALE_POSITION));
        assertEquals(stale, session.prepare(Side.RED, new CommandRequest(key, EndTurn.INSTANCE)));
        assertEquals(stale, session.prepareScreen(new CommandRequest(red, GameCommand.FINISH)));
        var wrong = Optional.of(new CommandResult.Rejected(RejectionReason.WRONG_SIDE));
        assertEquals(wrong, session.prepareScreen(new CommandRequest(key, EndTurn.INSTANCE)));
        assertEquals(wrong, session.prepare(Side.RED, new CommandRequest(red, GameCommand.FINISH)));
        assertTrue(session.pendingSave().isEmpty());
        assertTrue(session.prepare(Side.RED, new CommandRequest(red, EndTurn.INSTANCE)).isEmpty());
        session.confirm(session.pendingSave().orElseThrow());
        assertEquals(stale, session.prepareScreen(new CommandRequest(key, GameCommand.FINISH)));
        var close = new CommandRequest(session.current().screen().key(), GameCommand.FINISH);
        assertTrue(session.prepareScreen(close).isEmpty());
        session.confirm(session.pendingSave().orElseThrow());
        assertEquals(TurnPhase.CLOSED, session.current().game().turn().phase());
    }

    @Test
    void restoresTheSecondComputerAndShowsTheWinnerOnlyOnScreen(@TempDir Path root) throws IOException {
        var army = Orders.world().troops().add(Orders.TYPES.knight(), Side.BLUE, new Cell(5, 3));
        var red = Orders.advance(GameState.start(army.state(), Optional.empty(), 23));
        var blue = Orders.apply(red, Side.RED, EndTurn.INSTANCE);
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(blue);
            var map = files.readMap(number, 100000);
            assertEquals(6, ByteBuffer.wrap(files.readPosition(number, 100000)).getInt(4));
            var details = games.list().getFirst().details().orElseThrow();
            assertTrue(details.human().isEmpty());
            assertEquals(SaveEntry.Stage.OBSERVING, details.stage());
            try (var queue = games.open(number, SaveFailure::exit)) {
                var current = queue.current();
                assertEquals(blue.snapshot(), current.game().snapshot());
                var attack = new CommandRequest(current.key(Side.BLUE), Orders.to(Orders.HOME, army.id()));
                assertTrue(queue.commands(Side.BLUE).submit(attack).toCompletableFuture().join().changed());
                assertEquals(TurnPhase.OBSERVATION_END, queue.current().game().turn().phase());
                assertTrue(queue.current().forPlayer(Side.BLUE).pendingDecision().isEmpty());
            }
            assertEquals(SaveEntry.Stage.RESULT, games.list().getFirst().details().orElseThrow().stage());
            try (var queue = games.open(number, SaveFailure::exit)) {
                var screen = queue.current().screen();
                assertEquals(Optional.of(new MessageView.Victory(Side.BLUE)), screen.pendingDecision());
                var close = new CommandRequest(screen.key(), GameCommand.FINISH);
                assertTrue(queue.screenCommands().submit(close).toCompletableFuture().join().changed());
                assertEquals(TurnPhase.CLOSED, queue.current().game().turn().phase());
            }
            assertTrue(games.list().isEmpty());
            assertArrayEquals(map, files.readMap(number, 100000));
        }
    }
}
