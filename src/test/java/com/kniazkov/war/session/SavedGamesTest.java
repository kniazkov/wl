package com.kniazkov.war.session;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.SaveEntry;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Запись с настоящей очередью, перезапуск, повтор записи и окончательное закрытие. */
final class SavedGamesTest {
    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochMilli(1000), ZoneOffset.UTC);

    @TempDir
    Path root;

    @Test
    void resumesTheSameGameWithANewSessionAndDoesNotSaveEmptyActions() throws IOException {
        var initial = SessionScenario.orders(Side.RED);
        var cancel = new CancelOrder(Set.of(new UnitId(2)));
        UUID session;
        GameSnapshot expected;
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            assertEquals(1, games.create(initial));
            assertEquals(2, games.create(initial));
            assertEquals(List.of(2L, 1L), games.list().stream().map(SaveEntry::number).toList());
            byte[] original = files.readMap(1, 100000);
            try (var queue = games.open(1, SaveFailure::exit)) {
                session = queue.current().session();
                assertEquals(initial.snapshot(), queue.current().game().snapshot());
                assertEquals(CommandResult.Applied.INSTANCE, send(queue, Side.RED, cancel));
                var written = files.readPosition(1, 100000);
                assertEquals(CommandResult.Unchanged.INSTANCE, send(queue, Side.RED, cancel));
                var wrong = new CommandResult.Rejected(RejectionReason.WRONG_SIDE);
                assertEquals(wrong, send(queue, Side.BLUE, EndTurn.INSTANCE));
                assertArrayEquals(written, files.readPosition(1, 100000));
                assertEquals(CommandResult.Applied.INSTANCE, send(queue, Side.RED, EndTurn.INSTANCE));
                expected = queue.current().game().snapshot();
            }
            assertArrayEquals(original, files.readMap(1, 100000));
        }
        verifyRestart(session, expected);
    }

    private void verifyRestart(UUID session, GameSnapshot expected) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.1", Clock.offset(CLOCK, Duration.ofSeconds(1)));
            try (var queue = games.open(1, SaveFailure::exit)) {
                assertNotEquals(session, queue.current().session());
                assertEquals(0, queue.current().revision());
                assertEquals(expected, queue.current().game().snapshot());
                assertEquals(2, expected.world().orders().lastSequence(Side.RED));
                assertEquals(CommandResult.Applied.INSTANCE, send(queue, Side.BLUE, EndTurn.INSTANCE));
            }
            var latest = games.list().getFirst();
            assertEquals(1, latest.number());
            assertEquals("1.1", latest.application().orElseThrow());
            assertEquals(4, latest.details().orElseThrow().sequence());
            assertEquals(SaveEntry.Stage.ROUND_START, latest.details().orElseThrow().stage());
        }
    }

    @Test
    void retriesABattleWithoutRollingAgainOrAdvancingTheCounterTwice() throws Exception {
        var archer = Orders.world().troops().add(Orders.TYPES.archer(), Side.RED, Orders.FIELD);
        var target = new Cell(11, 11);
        var enemy = archer.state().troops().add(Orders.TYPES.orc(), Side.BLUE, target);
        var game = Orders.start(enemy.state());
        var attack = Orders.to(target, archer.id());
        var expected = Orders.apply(game, attack).snapshot();
        var errors = new LinkedBlockingQueue<SaveFailure>();
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(game);
            byte[] before = files.readPosition(number, 100000);
            try (var queue = games.open(number, errors::add)) {
                Path map = root.resolve("games/1.map");
                Path moved = Files.move(map, root.resolve("unavailable"));
                var request = new CommandRequest(queue.current().key(Side.RED), attack);
                var result = queue.commands(Side.RED).submit(request).toCompletableFuture();
                var error = errors.poll(5, TimeUnit.SECONDS);
                assertNotNull(error);
                assertArrayEquals(before, files.readPosition(number, 100000));
                assertEquals(game.snapshot(), queue.current().game().snapshot());
                Files.move(moved, map);
                assertTrue(error.retry());
                assertEquals(CommandResult.Applied.INSTANCE, result.get(5, TimeUnit.SECONDS));
                assertEquals(expected, queue.current().game().snapshot());
            }
            try (var loaded = games.open(number, SaveFailure::exit)) {
                assertEquals(expected, loaded.current().game().snapshot());
                var event = new Observation(Side.RED, HabitAction.ATTACK, HabitContext.FIELD, 1);
                assertEquals(1, loaded.current().forPlayer(Side.BLUE).observations().get(event));
                assertTrue(loaded.current().forPlayer(Side.RED).observations().isEmpty());
                assertTrue(loaded.current().events().isEmpty());
                assertEquals(2, games.list().getFirst().details().orElseThrow().sequence());
            }
        }
    }

    @Test
    void obsoleteSessionCannotOverwriteAReopenedPosition() throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(SessionScenario.orders(Side.RED));
            try (var first = games.open(number, SaveFailure::exit);
                 var second = games.open(number, SaveFailure::exit)) {
                send(second, Side.RED, EndTurn.INSTANCE);
                byte[] expected = files.readPosition(number, 100000);
                var cancel = new CancelOrder(Set.of(new UnitId(1)));
                assertThrows(CompletionException.class, () -> send(first, Side.RED, cancel));
                assertArrayEquals(expected, files.readPosition(number, 100000));
            }
        }
    }

    @Test
    void keepsTheFinalDecisionUntilItIsClosedThenNeverOffersTheGameAgain() throws IOException {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, new Cell(25, 25));
        var game = Orders.start(force.state());
        var waiting = Orders.apply(game, Orders.to(new Cell(29, 29), force.id()));
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(waiting);
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(waiting.snapshot(), queue.current().game().snapshot());
                send(queue, Side.RED, FieldCommand.Go.INSTANCE);
                assertEquals(TurnPhase.VICTORY, queue.current().game().turn().phase());
            }
            assertEquals(SaveEntry.Stage.RESULT, games.list().getFirst().details().orElseThrow().stage());
            try (var queue = games.open(number, SaveFailure::exit)) {
                send(queue, Side.RED, GameCommand.FINISH);
            }
            assertTrue(games.list().isEmpty());
            assertThrows(IOException.class, () -> games.open(number, SaveFailure::exit));
            assertEquals(number + 1, games.create(game));
        }
    }

    @Test
    void checksTheSelectedRevisionAndRevokesTheOldWriterBeforeNumberReuse() throws IOException {
        var initial = SessionScenario.orders(Side.RED);
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "1.0", CLOCK);
            long number = games.create(initial);
            var old = games.list().getFirst();
            try (var queue = games.open(number, SaveFailure::exit)) {
                send(queue, Side.RED, new CancelOrder(Set.of(new UnitId(1))));
                var latest = games.list().getFirst();
                assertNotEquals(old, latest);
                assertThrows(IOException.class, () -> games.delete(old));
                assertEquals(List.of(latest), games.list());
                games.delete(latest);
                assertTrue(games.list().isEmpty());
                assertEquals(number, games.create(initial));
                var bytes = files.readPosition(number, 100000);
                assertThrows(CompletionException.class, () -> send(queue, Side.RED, EndTurn.INSTANCE));
                assertArrayEquals(bytes, files.readPosition(number, 100000));
            }
        }
    }

    static CommandResult send(CommandQueue queue, Side sender, Command command) {
        var request = new CommandRequest(queue.current().key(sender), command);
        return queue.commands(sender).submit(request).toCompletableFuture().join();
    }
}
