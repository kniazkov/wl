package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AirSeaPass;
import com.kniazkov.war.ai.ferry.FlightPass;
import com.kniazkov.war.ai.ferry.KnightJourney;
import com.kniazkov.war.ai.ferry.KnightPlans;
import com.kniazkov.war.ai.ferry.KnightSchedule;
import com.kniazkov.war.ai.ferry.KnightStep;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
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
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Фиксированные примеры P05/P06 сверяются с настоящими приказами и возобновлением партии. */
final class KnightJourneyTest {
    private static final Cell START = new Cell(1, 10);
    private static final Cell SECOND = new Cell(9, 10);
    private static final Cell THIRD = new Cell(17, 10);
    private static final Cell SHIP = new Cell(26, 10);
    private static final Cell TARGET = new Cell(46, 10);

    @TempDir
    Path root;

    @Test
    void p051OneCellRequiresPreparingTheSecondGriffinBeforeDeparture() {
        var setup = setup(Terrain.WATER, 1);
        var current = flight(setup.game(), setup, THIRD, 0).relay().orElseThrow();
        assertEquals(1, current.arrivalRound());
        var options = flight(setup.game(), setup, THIRD, 1);
        var plan = options.best().orElseThrow();
        assertEquals(options.prepared().orElseThrow(), plan);
        assertEquals(1, plan.arrivalRound());
        assertFalse(plan.attackReady());
        var prep = plan.steps().getFirst();
        assertTrue(prep.preparation());
        assertEquals(SECOND, prep.to());
        assertEquals(14, prep.remaining().get(setup.second()));
        var arrived = run(setup.game(), plan, 0, 0);
        assertEquals(THIRD, arrived.world().troops().location(setup.knight()).orElseThrow());
        assertEquals(0, arrived.world().unit(setup.knight()).orElseThrow().remainingMovement());
        assertEquals(SECOND, arrived.world().troops().location(setup.first()).orElseThrow());
    }

    @Test
    void readyGriffinsWorkOnPlainsWaterAndMountainsWithoutRestoringKnightPoints() {
        for (var terrain : List.of(Terrain.PLAIN, Terrain.WATER, Terrain.MOUNTAINS)) {
            var setup = setup(terrain, 0);
            var plan = flight(setup.game(), setup, THIRD, 0).best().orElseThrow();
            assertEquals(0, plan.arrivalRound());
            assertEquals(2, plan.steps().size());
            var arrived = run(setup.game(), plan, 0, 0);
            assertEquals(0, arrived.world().unit(setup.knight()).orElseThrow().remainingMovement());
            assertEquals(SECOND, arrived.world().troops().location(setup.first()).orElseThrow());
            var selfFlight = setup.game().world().withBonuses(setup.knight(), List.of(Bonus.FLIGHT));
            var withBonus = setup.game().pickups().afterEvent(Side.RED, selfFlight, List.of());
            var own = flight(withBonus, setup, THIRD, 0).best().orElseThrow();
            assertTrue(own.arrivalRound() > 0);
        }
    }

    @Test
    void p061FivePassengersFitAtTheMeetingSixDoNot() {
        for (int passengers : List.of(5, 6)) {
            var setup = sea(passengers);
            var options = mixed(setup.game(), setup, SHIP);
            if (passengers == 5) {
                var plan = options.best().orElseThrow();
                assertEquals(0, plan.arrivalRound());
                assertEquals(8, plan.steps().getLast().occupants().size());
                run(setup.game(), plan, 0, 0);
                var fullJourney = mixed(setup.game(), setup, TARGET).best().orElseThrow();
                assertEquals(0, fullJourney.arrivalRound());
                var cargo = fullJourney.steps().getLast();
                assertEquals(7, cargo.members().size());
                assertEquals(7, cargo.occupants().size());
                run(setup.game(), fullJourney, 0, 0);
            } else {
                assertTrue(options.best().isEmpty());
            }
        }
    }

    @Test
    void fourTransportsCoverFortyFiveCellsAndContinueAfterReload() throws IOException {
        var setup = sea(0);
        var plan = mixed(setup.game(), setup, TARGET).best().orElseThrow();
        assertEquals(0, plan.arrivalRound());
        assertFalse(plan.attackReady());
        assertEquals(List.of(SECOND, THIRD, SHIP, TARGET), plan.steps().stream().map(KnightStep::to).toList());
        var atMeeting = execute(setup.game(), plan.steps().getFirst());
        var restored = reload(atMeeting);
        assertEquals(run(atMeeting, plan, 1, 0).snapshot(), run(restored, plan, 1, 0).snapshot());
        var finalGame = run(restored, plan, 1, 0);
        assertEquals(TARGET, finalGame.world().troops().location(setup.knight()).orElseThrow());
        var missing = Orders.apply(restored, new Dismiss(Set.of(setup.second())));
        var next = AirSeaPass.INSTANCE.analyze(new KnightJourney(Strait.view(missing).inspection(),
                setup.knight(), setup.first(), TARGET, 0, Set.of())).best().orElseThrow();
        assertFalse(next.carriers().contains(setup.second()));
        assertTrue(next.arrivalRound() > 0);
    }

    @Test
    void aShipCanCarryItsPassengersToAGriffinAndTheKnightCanFlyAway() {
        var builder = Orders.map();
        for (int x = 1; x < 20; x++) {
            builder.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var finish = new Cell(16, 16);
        builder.terrain(finish, Terrain.MOUNTAINS);
        var world = new WorldState(builder.build(), Orders.castles());
        var ship = world.troops().add(TYPES.ship(), Side.RED, START);
        var knight = ship.state().troops().add(TYPES.knight(), Side.RED, START);
        var foot = knight.state().troops().add(TYPES.spearman(), Side.RED, START);
        var griffin = foot.state().troops().add(TYPES.griffin(), Side.RED, SECOND);
        var game = Orders.start(griffin.state());
        var query = new KnightJourney(Strait.view(game).inspection(), knight.id(), ship.id(), finish, 0, Set.of());
        var plan = AirSeaPass.INSTANCE.analyze(query).best().orElseThrow();
        assertEquals(0, plan.arrivalRound());
        assertEquals(Set.of(ship.id(), knight.id(), foot.id()), plan.steps().getFirst().members());
        var arrived = run(game, plan, 0, 0);
        assertEquals(finish, arrived.world().troops().location(knight.id()).orElseThrow());
        assertEquals(SECOND, arrived.world().troops().location(foot.id()).orElseThrow());
        assertEquals(SECOND, arrived.world().troops().location(ship.id()).orElseThrow());
        assertEquals(0, arrived.world().unit(knight.id()).orElseThrow().remainingMovement());
    }

    private static KnightPlans flight(GameState game, Setup setup, Cell target, int departure) {
        var graph = PositionGraphPass.INSTANCE.analyze(Strait.view(game));
        var query = new KnightJourney(graph.facts(), setup.knight(), setup.first(), target, departure, Set.of());
        var before = game.snapshot();
        var result = FlightPass.INSTANCE.analyze(query);
        assertEquals(result, FlightPass.INSTANCE.analyze(query));
        assertEquals(before, game.snapshot());
        return result;
    }

    private static KnightPlans mixed(GameState game, Setup setup, Cell target) {
        var query = new KnightJourney(Strait.view(game).inspection(), setup.knight(), setup.first(),
                target, 0, Set.of());
        var before = game.snapshot();
        var result = AirSeaPass.INSTANCE.analyze(query);
        assertEquals(result, AirSeaPass.INSTANCE.analyze(query));
        assertEquals(before, game.snapshot());
        return result;
    }

    private static GameState run(GameState game, KnightSchedule schedule, int first, int startRound) {
        var current = game;
        int round = startRound;
        for (var step : schedule.steps().subList(first, schedule.steps().size())) {
            while (round < step.round()) {
                var blue = Orders.apply(current, EndTurn.INSTANCE);
                current = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
                round++;
            }
            current = execute(current, step);
        }
        return current;
    }

    private static GameState execute(GameState game, KnightStep step) {
        var arrived = Orders.apply(game, step.command());
        for (var member : step.members()) {
            assertEquals(step.to(), arrived.world().troops().location(member).orElseThrow());
            assertEquals(step.remaining().get(member), arrived.world().unit(member).orElseThrow().remainingMovement());
        }
        assertEquals(Set.copyOf(step.occupants()), arrived.world().troops().stackAt(step.to()).orElseThrow().members()
                .stream().map(id -> arrived.world().unit(id).orElseThrow()).collect(Collectors.toSet()));
        var left = arrived.world().troops().stackAt(step.from()).stream().flatMap(stack -> stack.members().stream())
                .map(id -> arrived.world().unit(id).orElseThrow()).collect(Collectors.toSet());
        assertEquals(Set.copyOf(step.left()), left);
        return arrived;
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

    private static Setup setup(Terrain terrain, int offset) {
        var map = Orders.map();
        for (int x = 0; x < 24; x++) {
            for (int y = 8; y < 13; y++) {
                map.terrain(new Cell(x, y), terrain);
            }
        }
        var world = new WorldState(map.build(), Orders.castles());
        var first = world.troops().add(TYPES.griffin(), Side.RED, START);
        var knight = first.state().troops().add(TYPES.knight(), Side.RED, START);
        var second = knight.state().troops().add(TYPES.griffin(), Side.RED, new Cell(SECOND.x() + offset, SECOND.y()));
        return new Setup(Orders.start(second.state()), knight.id(), first.id(), second.id());
    }

    private static Setup sea(int passengers) {
        var map = Orders.map();
        for (int x = 1; x <= 50; x++) {
            map.terrain(new Cell(x, 10), Terrain.WATER);
        }
        var world = new WorldState(map.build(), Orders.castles());
        var first = world.troops().add(TYPES.griffin(), Side.RED, START);
        var knight = first.state().troops().add(TYPES.knight(), Side.RED, START);
        var second = knight.state().troops().add(TYPES.pegasus(), Side.RED, SECOND);
        var third = second.state().troops().add(TYPES.dragon(), Side.RED, THIRD);
        var ship = third.state().troops().add(TYPES.ship(), Side.RED, SHIP);
        var latest = ship.state();
        for (int i = 0; i < passengers; i++) {
            latest = latest.troops().add(TYPES.spearman(), Side.RED, SHIP).state();
        }
        return new Setup(Orders.start(latest), knight.id(), first.id(), second.id());
    }

    private record Setup(GameState game, UnitId knight, UnitId first, UnitId second) {
    }
}
