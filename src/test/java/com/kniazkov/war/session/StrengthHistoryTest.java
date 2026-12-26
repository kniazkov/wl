package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.strength.Comparison;
import com.kniazkov.war.ai.strength.SideStrengthPass;
import com.kniazkov.war.ai.strength.StrengthHistoryPass;
import com.kniazkov.war.ai.strength.StrengthTrend;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.strength.RoundStrength;
import com.kniazkov.war.core.view.strength.SideScore;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P13: настоящий цикл очереди и автосохранений вокруг входного примера динамики. */
final class StrengthHistoryTest {
    private static final int[] RED = {80, 75, 60, 80, 80};

    @TempDir
    Path root;

    @Test
    void exampleP13OneReloadsFiveRoundsAndComparesTheSameOpponent() throws IOException {
        try (var files = GameDirectory.open(root)) {
            var calls = new AtomicInteger();
            var games = new SavedGames(files, "test", Clock.systemUTC(), position -> {
                calls.incrementAndGet();
                assertEquals(TurnPhase.ASSESSMENT, position.turn().phase().orElseThrow());
                return Optional.of(input(position));
            });
            long uninterrupted = games.create(initial());
            long reloaded = games.create(initial());
            try (var queue = games.open(uninterrupted, SaveFailure::exit)) {
                through(queue, 5);
                assertExample(queue);
                for (int round = 1; round <= 5; round++) {
                    try (var resumed = games.open(reloaded, SaveFailure::exit)) {
                        through(resumed, round);
                    }
                }
                try (var resumed = games.open(reloaded, SaveFailure::exit)) {
                    assertExample(resumed);
                    assertEquals(queue.current().game().snapshot(), resumed.current().game().snapshot());
                    assertEquals(20, calls.get());
                }
            }
        }
    }

    private static void assertExample(CommandQueue queue) {
        var player = queue.current().forPlayer(Side.RED);
        var saved = queue.current().game().snapshot();
        assertEquals(Set.of(2, 3, 4, 5), player.strengthHistory().keySet());
        var trend = StrengthHistoryPass.INSTANCE.analyze(new PositionGraph(player)).get(Side.BLUE);
        assertEquals(2, trend.before().orElseThrow().round());
        assertEquals(5, trend.now().orElseThrow().round());
        assertEquals(0.75, trend.before().orElseThrow().ratio().orElseThrow());
        assertEquals(0.80, trend.now().orElseThrow().ratio().orElseThrow());
        assertEquals(StrengthTrend.Direction.IMPROVING, trend.direction());
        assertEquals(trend, StrengthHistoryPass.INSTANCE.analyze(new PositionGraph(player)).get(Side.BLUE));
        assertEquals(saved, queue.current().game().snapshot());
        assertFalse(player.strengthHistory().equals(queue.current().forPlayer(Side.BLUE).strengthHistory()));
        assertTrue(queue.current().screen().strengthHistory().isEmpty());
    }

    @Test
    void firstRoundHasNoTrendAndMissingHistoryIsNotEqualStrength() throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC(), position -> Optional.of(input(position)));
            long number = games.create(initial());
            try (var queue = games.open(number, SaveFailure::exit)) {
                through(queue, 1);
                var graph = new PositionGraph(queue.current().forPlayer(Side.RED));
                var result = StrengthHistoryPass.INSTANCE.analyze(graph);
                assertEquals(StrengthTrend.Direction.UNKNOWN, result.get(Side.BLUE).direction());
                assertTrue(result.get(Side.BLUE).now().isPresent());
            }
            long old = games.create(Orders.start(Orders.world()));
            try (var queue = games.open(old, SaveFailure::exit)) {
                through(queue, 3);
                var player = queue.current().forPlayer(Side.BLUE);
                var result = StrengthHistoryPass.INSTANCE.analyze(new PositionGraph(player)).get(Side.RED);
                assertTrue(result.before().isEmpty());
                assertEquals(StrengthTrend.Direction.UNKNOWN, result.direction());
            }
        }
    }

    @Test
    void eliminatedOpponentIsExcludedEvenWhenItsOldScoreRemains() throws IOException {
        var force = Orders.world().troops().add(Orders.TYPES.griffin(), Side.RED, new Cell(25, 25));
        var game = GameState.start(force.state(), Optional.empty(), 17);
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC(), position -> Optional.of(input(position)));
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                through(queue, 1);
                assertTrue(queue.current().forPlayer(Side.RED).strengthHistory().get(1).sides().containsKey(Side.BLUE));
                assertEquals(CommandResult.Applied.INSTANCE,
                        SavedGamesTest.send(queue, Side.RED, Orders.to(new Cell(29, 29), force.id())));
                assertEquals(CommandResult.Applied.INSTANCE,
                        SavedGamesTest.send(queue, Side.RED, FieldCommand.Go.INSTANCE));
                var graph = new PositionGraph(queue.current().forPlayer(Side.RED));
                assertTrue(StrengthHistoryPass.INSTANCE.analyze(graph).isEmpty());
                assertTrue(StrengthHistoryPass.INSTANCE.compare(graph, Side.RED, Side.BLUE).isEmpty());
                assertEquals(SideScore.ZERO, SideStrengthPass.INSTANCE.analyze(graph).score(Side.BLUE));
            }
        }
    }

    @Test
    void crossProductsDistinguishUnchangedAndZeroStrengthFromMissing() {
        assertEquals(StrengthTrend.Direction.SAME, trend(50, 100, 75, 150).direction());
        assertEquals(StrengthTrend.Direction.WORSENING, trend(90, 150, 50, 100).direction());
        assertEquals(StrengthTrend.Direction.IMPROVING, trend(50, 100, 90, 150).direction());
        assertEquals(StrengthTrend.Direction.IMPROVING, trend(50, 100, 1, 0).direction());
        assertEquals(StrengthTrend.Direction.WORSENING, trend(50, 100, 0, 1).direction());
        assertEquals(StrengthTrend.Direction.UNKNOWN, trend(0, 0, 50, 100).direction());
    }

    private static StrengthTrend trend(double own, double other, double laterOwn, double laterOther) {
        return new StrengthTrend(Optional.of(new Comparison(1, new SideScore(own, 0, 0),
                new SideScore(other, 0, 0))), Optional.of(new Comparison(4, new SideScore(laterOwn, 0, 0),
                    new SideScore(laterOther, 0, 0))));
    }

    private static GameState initial() {
        return GameState.start(Orders.world(), Optional.empty(), 17);
    }

    private static RoundStrength input(PlayerPosition position) {
        int round = position.round();
        var values = RED[round - 1];
        double red = position.key().observer() == Side.RED ? values : values - 3;
        return new RoundStrength(round, Map.of(Side.RED, new SideScore(red, 0, 0),
                Side.BLUE, new SideScore(100, 0, 0)));
    }

    private static void through(CommandQueue queue, int round) {
        while (queue.current().game().turn().round() < round
                || queue.current().game().turn().phase() != TurnPhase.ORDERS) {
            var turn = queue.current().game().turn();
            var result = switch (turn.phase()) {
                case ORDERS -> SavedGamesTest.send(queue, turn.side().orElseThrow(), EndTurn.INSTANCE);
                case RECRUITMENT_DECISION ->
                        SavedGamesTest.send(queue, turn.side().orElseThrow(), RecruitmentCommand.DECLINE);
                default -> queue.advance(queue.current()).toCompletableFuture().join();
            };
            assertEquals(CommandResult.Applied.INSTANCE, result);
        }
    }

}
