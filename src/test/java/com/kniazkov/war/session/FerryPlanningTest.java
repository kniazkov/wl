package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.ferry.FerryPass;
import com.kniazkov.war.ai.ferry.FerryPlans;
import com.kniazkov.war.ai.ferry.FerryQuery;
import com.kniazkov.war.ai.ferry.FerrySchedule;
import com.kniazkov.war.ai.ferry.FerryStep;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.tactics.Fleet;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** P04: прогноз и исполнение совпадают на встречах, после подготовки и после загрузки. */
final class FerryPlanningTest {
    private static final Cell START = new Cell(1, 10);
    private static final Cell SECOND = new Cell(21, 10);
    private static final Cell THIRD = new Cell(41, 10);
    private static final Cell BERTH = new Cell(61, 10);
    private static final Cell BANK = new Cell(62, 9);

    @TempDir
    Path root;

    @Test
    void p041ThreeShipsCoverSixtyCellsInOneRoundAndLandAfterRefresh() throws IOException {
        var scenario = scenario(0, 0);
        var alternatives = plans(scenario.game(), scenario, 0);
        var schedule = alternatives.best().orElseThrow();
        assertEquals(0, schedule.berthRound());
        assertEquals(1, schedule.landingRound());
        assertEquals(3, alternatives.direct().orElseThrow().landingRound());
        var sails = schedule.steps().stream().filter(step -> step.kind() == FerryStep.Kind.SAIL).toList();
        assertEquals(List.of(SECOND, THIRD, BERTH), sails.stream().map(FerryStep::to).toList());
        assertEquals(List.of(scenario.first(), scenario.second(), scenario.third()),
                sails.stream().map(FerryStep::ship).toList());
        assertEquals(List.of(0, 0, 1), sails.stream().map(step -> step.freeSeats().orElseThrow()).toList());
        assertEquals(8, sails.getFirst().occupants().size());
        for (var id : scenario.cargo()) {
            assertEquals(0, sails.getFirst().remaining().get(id));
        }
        assertEquals(20, sails.getFirst().occupants().stream().filter(unit -> unit.id().equals(scenario.second()))
                .findFirst().orElseThrow().remainingMovement());
        var first = execute(scenario.game(), sails.getFirst());
        var restored = reload(first);
        var continued = run(restored, schedule, 1);
        var uninterrupted = run(first, schedule, 1);
        assertEquals(uninterrupted.snapshot(), continued.snapshot());
        for (var id : scenario.cargo()) {
            assertEquals(BANK, continued.world().troops().location(id).orElseThrow());
            assertEquals(10, continued.world().unit(id).orElseThrow().remainingMovement());
        }
        assertEquals(BERTH, continued.world().troops().location(scenario.third()).orElseThrow());
        assertEquals(20, continued.world().unit(scenario.third()).orElseThrow().remainingMovement());
    }

    @Test
    void oneStepOffsetsTriggerPreparationBeforeThePlannedDeparture() {
        var scenario = scenario(1, 1);
        var choices = plans(scenario.game(), scenario, 1);
        var schedule = choices.best().orElseThrow();
        assertEquals(choices.prepared().orElseThrow(), schedule);
        var preparations = schedule.steps().stream().filter(step -> step.kind() == FerryStep.Kind.PREPARE).toList();
        assertEquals(List.of(SECOND, THIRD), preparations.stream().map(FerryStep::to).toList());
        assertEquals(List.of(scenario.second(), scenario.third()), preparations.stream().map(FerryStep::ship).toList());
        assertTrue(preparations.stream().allMatch(step -> step.round() == 0));
        assertEquals(1, schedule.berthRound());
        assertEquals(2, schedule.landingRound());
        var arrived = run(scenario.game(), schedule, 0);
        assertEquals(BANK, arrived.world().troops().location(scenario.cargo().iterator().next()).orElseThrow());
    }

    @Test
    void liveFleetPreparesAShiftedShipAndReplansWhenItDisappears() {
        var scenario = scenario(1, 0);
        var game = scenario.game();
        var fleet = new Fleet(new DistanceAtlas(game.world().map(), 4));
        var first = fleet.next(Strait.view(game).inspection(), Set.of()).orElseThrow();
        var preparation = (FieldCommand.MoveTo) first;
        assertEquals(Set.of(scenario.second()), preparation.units());
        assertEquals(SECOND, preparation.target());
        var prepared = Orders.apply(game, preparation);
        var wandered = Orders.apply(prepared,
                Orders.to(new Cell(SECOND.x() + 1, SECOND.y()), scenario.second()));
        var reposition = fleet.next(Strait.view(wandered).inspection(), Set.of()).orElseThrow();
        assertEquals(preparation, reposition);
        var recovered = Orders.apply(wandered, reposition);
        var missing = Orders.apply(recovered, new Dismiss(Set.of(scenario.second())));
        var recomputed = plans(missing, scenario, 0).best().orElseThrow();
        assertFalse(recomputed.ships().contains(scenario.second()));
        assertTrue(recomputed.berthRound() > 0);
        assertTrue(recomputed.steps().stream().noneMatch(step -> step.members().contains(scenario.second())));
        var next = fleet.next(Strait.view(missing).inspection(), Set.of()).orElseThrow();
        var moved = (FieldCommand.MoveTo) next;
        assertFalse(moved.units().contains(scenario.second()));
        Orders.apply(missing, moved);
    }

    @Test
    void noChainUsesTheDirectAlternativeAndAForeignBlockStopsTheSchedule() {
        var scenario = scenario(0, 0);
        var game = Orders.apply(Orders.apply(scenario.game(), new Dismiss(Set.of(scenario.second()))),
                new Dismiss(Set.of(scenario.third())));
        var choices = plans(game, scenario, 0);
        assertEquals(choices.direct(), choices.best());
        assertEquals(Set.of(scenario.first()), choices.best().orElseThrow().ships());
        var blocked = game.world().troops().add(TYPES.ship(), Side.BLUE, new Cell(12, 10));
        var before = game.pickups().afterEvent(Side.RED, blocked.state(), List.of());
        assertTrue(plans(before, scenario, 0).best().isEmpty());
    }

    private static FerryPlans plans(GameState game, Scenario scenario, int departure) {
        var player = Strait.view(game);
        var graph = PositionGraphPass.INSTANCE.analyze(player);
        var input = new FerryQuery(graph.facts(), scenario.first(), scenario.cargo(), BERTH, BANK, departure, Set.of());
        var request = new PassRequest<>(graph.key(), input);
        var plans = request.run(FerryPass.INSTANCE).valueFor(graph.key()).orElseThrow();
        var before = game.snapshot();
        assertEquals(plans, request.run(FerryPass.INSTANCE).valueFor(graph.key()).orElseThrow());
        assertEquals(before, game.snapshot());
        return plans;
    }

    private static GameState run(GameState game, FerrySchedule schedule, int firstStep) {
        var current = game;
        int round = 0;
        for (var step : schedule.steps().subList(firstStep, schedule.steps().size())) {
            while (round < step.round()) {
                var blue = Orders.apply(current, EndTurn.INSTANCE);
                current = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
                round++;
            }
            current = execute(current, step);
        }
        return current;
    }

    private static GameState execute(GameState game, FerryStep step) {
        var result = Orders.apply(game, step.command());
        for (var member : step.members()) {
            assertEquals(step.to(), result.world().troops().location(member).orElseThrow());
            assertEquals(step.remaining().get(member), result.world().unit(member).orElseThrow().remainingMovement());
        }
        var stack = result.world().troops().stackAt(step.to()).orElseThrow().members().stream()
                .map(id -> result.world().unit(id).orElseThrow()).collect(Collectors.toSet());
        assertEquals(Set.copyOf(step.occupants()), stack);
        return result;
    }

    private GameState reload(GameState game) throws IOException {
        try (var files = GameDirectory.open(root)) {
            var games = new SavedGames(files, "test", Clock.systemUTC());
            long number = games.create(game);
            try (var queue = games.open(number, SaveFailure::exit)) {
                assertEquals(game.snapshot(), queue.current().game().snapshot());
                return queue.current().game();
            }
        }
    }

    private static Scenario scenario(int middleOffset, int lastOffset) {
        var home = new Cell(0, 3);
        var enemy = new Cell(62, 10);
        var map = Strait.channel(1, 61, 10).place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy));
        var world = new WorldState(map.build(), Map.of(home, Orders.castles().get(HOME),
                enemy, Orders.castles().get(Orders.ENEMY)));
        var first = world.troops().add(TYPES.ship(), Side.RED, START);
        var second = first.state().troops().add(TYPES.ship(), Side.RED, new Cell(SECOND.x() + middleOffset, 10));
        var third = second.state().troops().add(TYPES.ship(), Side.RED, new Cell(THIRD.x() + lastOffset, 10));
        var latest = third.state();
        var cargo = new HashSet<UnitId>();
        for (int i = 0; i < 6; i++) {
            var foot = latest.troops().add(TYPES.spearman(), Side.RED, START);
            latest = foot.state();
            cargo.add(foot.id());
        }
        return new Scenario(Orders.start(latest), first.id(), second.id(), third.id(), Set.copyOf(cargo));
    }

    private record Scenario(GameState game, UnitId first, UnitId second, UnitId third, Set<UnitId> cargo) {
    }
}
