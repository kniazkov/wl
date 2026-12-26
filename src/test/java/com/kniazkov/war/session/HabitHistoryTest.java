package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.habit.HabitPass;
import com.kniazkov.war.ai.habit.HabitWeights;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import com.kniazkov.war.core.view.habit.Observation;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundProgress;
import com.kniazkov.war.session.archive.SavedGames;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.queue.SaveFailure;
import com.kniazkov.war.storage.GameDirectory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P02: реальные действия, вес, раздельная память и возобновление на границе раунда. */
final class HabitHistoryTest {
    private static final List<Cell> TARGETS = List.of(new Cell(12, 12), new Cell(20, 12),
            new Cell(30, 12), new Cell(38, 12));
    private static final Cell ORANGE_HOME = new Cell(50, 31);
    private static final Cell RED_THREAT = new Cell(44, 20);
    private static final Cell ORANGE_THREAT = new Cell(48, 40);

    @TempDir
    Path root;

    @Test
    void p021FourRealAssaultsAgeToOneFreshRetreatAfterTwentyRoundsEvenAfterReload() throws IOException {
        var scenario = scenario();
        var captured = capture(scenario);
        var baseline = weights(captured, Side.BLUE);
        assertEquals(4.0, baseline.weight(Side.RED, HabitAction.ASSAULT, HabitContext.CASTLE));
        assertEquals(0.0, baseline.weight(Side.ORANGE, HabitAction.ASSAULT, HabitContext.CASTLE));
        var boundary = Orders.apply(Orders.apply(Orders.apply(captured, EndTurn.INSTANCE),
                Side.ORANGE, EndTurn.INSTANCE), Side.BLUE, EndTurn.INSTANCE);
        assertEquals(TurnPhase.PRODUCTION, boundary.turn().phase());
        var loaded = reload(boundary);
        assertEquals(boundary.snapshot(), loaded.snapshot());
        double[] expected = {4, 2, 1};
        int[] rounds = {1, 11, 21};
        for (int i = 0; i < rounds.length; i++) {
            var continuous = round(boundary, rounds[i]);
            var resumed = round(loaded, rounds[i]);
            assertEquals(weights(continuous, Side.BLUE), weights(resumed, Side.BLUE));
            assertEquals(expected[i], assault(continuous, Side.BLUE));
            ResponseHistoryOracle.check(continuous, expected[i]);
            ResponseHistoryOracle.check(resumed, expected[i]);
        }
        var twenty = round(boundary, 21);
        var fled = Orders.apply(twenty, Orders.to(away(RED_THREAT), scenario.redRetreat()));
        assertEquals(1.0, assault(fled, Side.BLUE));
        assertEquals(1.0, weights(fled, Side.BLUE).weight(Side.RED, HabitAction.RETREAT, HabitContext.CASTLE));
        assertEquals(0.0, weights(fled, Side.BLUE).weight(Side.RED, HabitAction.RETREAT, HabitContext.FIELD));
        assertEquals(4.0 * StrictMath.pow(2.0, -0.5), assault(round(boundary, 6), Side.BLUE), 1e-12);
    }

    @Test
    void simultaneousObserversOnlyRememberTheOtherSideAndTheExecutedChoice() {
        var scenario = scenario();
        var attacked = capture(scenario);
        var red = Orders.apply(attacked, EndTurn.INSTANCE);
        var orange = Orders.apply(red, Side.ORANGE, Orders.to(away(ORANGE_THREAT), scenario.orangeRetreat()));
        var view = new SessionPosition(orange);
        var blue = view.forPlayer(Side.BLUE);
        var snapshot = orange.snapshot();
        var attack = new Observation(Side.RED, HabitAction.ASSAULT, HabitContext.CASTLE, 1);
        var retreat = new Observation(Side.ORANGE, HabitAction.RETREAT, HabitContext.CASTLE, 1);
        assertEquals(4, blue.observations().get(attack));
        assertEquals(1, blue.observations().get(retreat));
        assertEquals(1, view.forPlayer(Side.RED).observations().get(retreat));
        assertEquals(4, view.forPlayer(Side.ORANGE).observations().get(attack));
        assertFalse(view.forPlayer(Side.RED).observations().containsKey(attack));
        assertFalse(view.forPlayer(Side.ORANGE).observations().containsKey(retreat));
        assertEquals(0.0, weights(orange, Side.BLUE).weight(Side.ORANGE, HabitAction.ASSAULT, HabitContext.CASTLE));
        assertEquals(weights(orange, Side.BLUE), weights(orange, Side.BLUE));
        assertSame(snapshot, orange.snapshot());
        assertThrows(UnsupportedOperationException.class, () -> blue.observations().clear());
        assertTrue(new SessionPosition(scenario.game()).forPlayer(Side.BLUE).observations().isEmpty());
    }

    @Test
    void onePointRoadMoveIsNotARefusalToAttack() {
        var road = away(RED_THREAT);
        var source = new Cell(43, 19);
        var map = Orders.map().place(new MapObject(MapObject.Type.CASTLE, RED_THREAT)).road(road).build();
        var towns = new HashMap<>(Orders.castles());
        towns.put(RED_THREAT, CastleState.neutral(spec(), 1));
        var actor = new WorldState(map, towns).troops().add(TYPES.cavalry(), Side.RED, source);
        var game = Orders.start(actor.state());
        var old = game.snapshot();
        var changed = game.world().withRemainingMovement(actor.id(), 1);
        var state = GameState.restore(map, new GameSnapshot(changed.snapshot(), old.turn(), old.human(),
                old.messages(), old.random(), old.recruitment(), old.pendingPickups(), old.pendingCastle(),
                old.fronts(), old.marches(), old.habits(), old.strengths()));
        var moved = Orders.apply(state, Orders.to(road, actor.id()));
        assertEquals(road, moved.world().troops().location(actor.id()).orElseThrow());
        assertEquals(0.0, weights(moved, Side.BLUE).weight(Side.RED, HabitAction.RETREAT, HabitContext.CASTLE));
        assertEquals(1.0, weights(moved, Side.BLUE).weight(Side.RED, HabitAction.MARCH, HabitContext.TRAVEL));
    }

    private static Scenario scenario() {
        var map = Orders.map();
        var towns = new HashMap<>(Orders.castles());
        var neutral = new ArrayList<>(TARGETS);
        neutral.add(RED_THREAT);
        neutral.add(ORANGE_THREAT);
        for (var cell : neutral) {
            map.place(new MapObject(MapObject.Type.CASTLE, cell));
            towns.put(cell, CastleState.neutral(spec(), 1));
        }
        map.place(new MapObject(MapObject.Type.CASTLE, ORANGE_HOME));
        towns.put(ORANGE_HOME, CastleState.starting(spec(), Side.ORANGE));
        var world = new WorldState(map.build(), towns);
        var attackers = new ArrayList<UnitId>();
        for (var cell : TARGETS) {
            var actor = world.troops().add(TYPES.cavalry(), Side.RED, adjacent(cell));
            attackers.add(actor.id());
            world = actor.state();
        }
        var red = world.troops().add(TYPES.cavalry(), Side.RED, adjacent(RED_THREAT));
        var orange = red.state().troops().add(TYPES.cavalry(), Side.ORANGE, adjacent(ORANGE_THREAT));
        var game = Orders.start(orange.state());
        return new Scenario(game, attackers, red.id(), orange.id());
    }

    private static GameState capture(Scenario scenario) {
        var game = scenario.game();
        for (int i = 0; i < TARGETS.size(); i++) {
            game = Orders.apply(game, Orders.to(TARGETS.get(i), scenario.attackers().get(i)));
            game = Orders.apply(game, CastleCommand.Close.INSTANCE);
        }
        return game;
    }

    private static CastleSpec spec() {
        return new CastleSpec(35, List.of(TYPES.spearman(), TYPES.catapult()));
    }

    private static Cell adjacent(Cell target) {
        return new Cell(target.x() - 1, target.y() - 1);
    }

    private static Cell away(Cell target) {
        return new Cell(target.x() - 2, target.y() - 2);
    }

    private GameState reload(GameState game) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertTrue(queue.current().events().isEmpty());
                return queue.current().game();
            }
        }
    }

    private static GameState round(GameState start, int target) {
        var game = start;
        if (start.turn().round() == target) {
            return start;
        }
        for (int step = 0; step < 600; step++) {
            if (game.turn().round() == target && game.turn().phase() == TurnPhase.ORDERS) {
                return game;
            }
            var next = advance(game);
            assertFalse(next == game, "Не обработан этап " + game.turn());
            game = next;
        }
        throw new AssertionError("Не достигнут раунд " + target);
    }

    private static GameState advance(GameState game) {
        return switch (game.turn().phase()) {
            case ORDERS -> Orders.apply(game, game.turn().side().orElseThrow(), EndTurn.INSTANCE);
            case RECRUITMENT_DECISION -> Orders.apply(game, game.turn().side().orElseThrow(),
                    RecruitmentCommand.DECLINE);
            case DESERTION_NOTICE -> Orders.apply(game, GameCommand.CLOSE_DESERTION_NOTICE);
            case PRODUCTION_NOTICE -> Orders.apply(game, GameCommand.CLOSE_PRODUCTION_NOTICE);
            default -> RoundProgress.INSTANCE.advance(game).state();
        };
    }

    private static double assault(GameState game, Side observer) {
        return weights(game, observer).weight(Side.RED, HabitAction.ASSAULT, HabitContext.CASTLE);
    }

    private static HabitWeights weights(GameState game, Side observer) {
        var player = new SessionPosition(game).forPlayer(observer);
        var graph = new PassRequest<>(player.key(), player).run(PositionGraphPass.INSTANCE)
                .valueFor(player.key()).orElseThrow();
        return new PassRequest<>(graph.key(), graph).run(HabitPass.INSTANCE).valueFor(graph.key()).orElseThrow();
    }

    private record Scenario(GameState game, List<UnitId> attackers, UnitId redRetreat, UnitId orangeRetreat) {
    }
}
