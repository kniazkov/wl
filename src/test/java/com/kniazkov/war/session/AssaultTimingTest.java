package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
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

import static com.kniazkov.war.session.AssaultFixtures.nextRound;
import static com.kniazkov.war.session.AssaultFixtures.plan;
import static com.kniazkov.war.session.AssaultFixtures.run;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P07.1/P07.2: оплата атаки, разные границы раундов и обычный сохранённый приказ. */
final class AssaultTimingTest {
    @TempDir
    Path root;

    @Test
    void p071FivePlainStepsAllowAssaultNowSixRequireAnotherRoundAndNoRouteIsExplicit() {
        var goal = new Cell(17, 10);
        for (int steps : List.of(5, 6)) {
            var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                    .place(new MapObject(MapObject.Type.CASTLE, goal));
            var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED,
                    new Cell(16 - steps, 10));
            var game = Orders.start(foot.state());
            var result = plan(game, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
            assertEquals(steps - 5, result.time().orElseThrow());
            var won = run(game, result.best().orElseThrow(), 0, 0);
            assertEquals(Side.RED, won.world().castles().at(goal).owner());
        }
        var map = AssaultFixtures.mountains(goal).terrain(Orders.FIELD, Terrain.PLAIN);
        var isolated = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED, Orders.FIELD);
        assertTrue(plan(Orders.start(isolated.state()), Set.of(isolated.id()), goal, Moment.CURRENT, Set.of())
                .time().isEmpty());
    }

    @Test
    void onePointAtEachOfFourWallsIsNotAnAssaultAndFullTurnUsesFreshPoints() {
        var goal = new Cell(17, 10);
        for (var wall : List.of(new Cell(16, 10), new Cell(17, 9), new Cell(19, 10), new Cell(17, 12))) {
            var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                    .place(new MapObject(MapObject.Type.CASTLE, goal));
            var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED, wall);
            var game = Orders.start(foot.state());
            for (int points : List.of(1, 2)) {
                var ready = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(foot.id(), points),
                        List.of());
                var actual = plan(ready, Set.of(foot.id()), new Cell(18, 11), Moment.CURRENT, Set.of());
                assertEquals(2 - points, actual.time().orElseThrow());
                assertEquals(wall, actual.best().orElseThrow().approach());
                var full = plan(ready, Set.of(foot.id()), goal, Moment.FULL_TURN, Set.of());
                assertEquals(0, full.time().orElseThrow());
                var won = run(ready, actual.best().orElseThrow(), 0, 0);
                assertEquals(Side.RED, won.world().castles().at(goal).owner());
            }
        }
    }

    @Test
    void p072LongerRouteWithAnEarlierAttackWinsAndContinuesAfterReload() throws IOException {
        var goal = new Cell(13, 10);
        var start = new Cell(10, 11);
        var first = new Cell(9, 10);
        var second = new Cell(10, 9);
        var third = new Cell(11, 8);
        var fourth = new Cell(12, 9);
        var map = AssaultFixtures.mountains(goal).terrain(start, Terrain.PLAIN)
                .terrain(new Cell(11, 11), Terrain.FOREST).terrain(new Cell(12, 11), Terrain.FOREST)
                .terrain(first, Terrain.PLAIN).terrain(second, Terrain.PLAIN)
                .terrain(third, Terrain.HILLS).terrain(fourth, Terrain.FOREST);
        var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED, start);
        var game = Orders.start(foot.state());
        var ready = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(foot.id(), 4), List.of());
        var schedule = plan(ready, Set.of(foot.id()), goal, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(List.of(first, second, third, fourth, goal),
                schedule.steps().stream().map(AssaultStep::to).toList());
        assertEquals(List.of(0, 0, 1, 1, 1), schedule.steps().stream().map(AssaultStep::round).toList());
        assertEquals(2, schedule.steps().get(3).after().get(foot.id()));
        var shortest = RoutePredictionTest.predict(ready, start, goal, Set.of(foot.id()));
        assertEquals(2, shortest.arrival().orElseThrow().round());
        var atFirst = AssaultFixtures.execute(ready, schedule.steps().getFirst());
        var atSecond = AssaultFixtures.execute(atFirst, schedule.steps().get(1));
        var pending = Orders.apply(atSecond, schedule.steps().get(2).command());
        assertEquals(third, pending.world().snapshot().orders().orderOf(foot.id()).orElseThrow().destination());
        var restored = reload(pending);
        assertEquals(pending.snapshot(), restored.snapshot());
        var after = Orders.apply(nextRound(restored), Go.INSTANCE);
        assertEquals(third, after.world().troops().location(foot.id()).orElseThrow());
        assertEquals(8, after.world().unit(foot.id()).orElseThrow().remainingMovement());
        assertEquals(run(ready, schedule, 0, 0).snapshot(), run(after, schedule, 3, 1).snapshot());
    }

    @Test
    void sameCostDifferentRoundBoundaryAndCalculationKey() {
        var goal = new Cell(13, 10);
        var start = new Cell(10, 11);
        var map = AssaultFixtures.mountains(goal).terrain(start, Terrain.PLAIN)
                .terrain(new Cell(11, 11), Terrain.FOREST).terrain(new Cell(12, 11), Terrain.FOREST)
                .terrain(new Cell(9, 10), Terrain.PLAIN).terrain(new Cell(10, 9), Terrain.PLAIN)
                .terrain(new Cell(11, 8), Terrain.PLAIN).terrain(new Cell(12, 9), Terrain.FOREST);
        var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED, start);
        var game = Orders.start(foot.state());
        var ready = game.pickups().afterEvent(Side.RED, game.world().withRemainingMovement(foot.id(), 4), List.of());
        var result = plan(ready, Set.of(foot.id()), goal, Moment.CURRENT, Set.of());
        assertEquals(1, result.time().orElseThrow());
        var position = Strait.view(ready);
        var operation = new AssaultQuery(position.inspection(), start, Set.of(foot.id()), goal,
                Moment.CURRENT, Set.of());
        var full = new AssaultQuery(position.inspection(), start, Set.of(foot.id()), goal, Moment.FULL_TURN, Set.of());
        assertEquals(4, operation.key(position.key()).points().get(foot.id()));
        assertNotEquals(operation.key(position.key()), full.key(position.key()));
        assertEquals(operation.key(position.key()), operation.key(position.key()));
    }

    @Test
    void eachMemberOfAMixedGroupMustBeAbleToPayTheAttack() {
        var goal = new Cell(17, 10);
        var wall = new Cell(16, 10);
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                .place(new MapObject(MapObject.Type.CASTLE, goal));
        var foot = AssaultFixtures.world(map, goal).troops().add(TYPES.spearman(), Side.RED, wall);
        var archer = foot.state().troops().add(TYPES.archer(), Side.RED, wall);
        var game = Orders.start(archer.state());
        var tired = game.world().withRemainingMovement(foot.id(), 2).withRemainingMovement(archer.id(), 1);
        var ready = game.pickups().afterEvent(Side.RED, tired, List.of());
        var group = Set.of(foot.id(), archer.id());
        assertEquals(0, plan(ready, Set.of(foot.id()), goal, Moment.CURRENT, Set.of()).time().orElseThrow());
        var plan = plan(ready, group, goal, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(1, plan.round());
        assertEquals(group, plan.steps().getLast().members());
        assertEquals(Side.RED, run(ready, plan, 0, 0).world().castles().at(goal).owner());
    }

    @Test
    void occupiedCastleIsOnlyAttackedAfterOrdinaryConfirmation() {
        var goal = new Cell(17, 10);
        var wall = new Cell(15, 10);
        var map = new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, Orders.HOME))
                .place(new MapObject(MapObject.Type.CASTLE, goal));
        var attacker = AssaultFixtures.world(map, goal).troops().add(TYPES.dragon(), Side.RED, wall);
        var defender = attacker.state().troops().add(TYPES.spearman(), Side.BLUE, goal);
        var game = Orders.start(defender.state());
        var schedule = plan(game, Set.of(attacker.id()), goal, Moment.CURRENT, Set.of()).best().orElseThrow();
        assertEquals(0, schedule.round());
        var awaiting = Orders.apply(game, Orders.to(goal, attacker.id()));
        assertEquals(Side.BLUE, awaiting.world().castles().at(goal).owner());
        assertTrue(awaiting.world().snapshot().orders().orderOf(attacker.id()).orElseThrow().goal().awaiting());
        Orders.apply(awaiting, Go.INSTANCE);
    }

    private GameState reload(GameState game) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var saved = new SavedGames(files, "test", Clock.systemUTC());
            long number = saved.create(game);
            try (var queue = saved.open(number, SaveFailure::exit)) {
                return queue.current().game();
            }
        }
    }
}
