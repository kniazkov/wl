package com.kniazkov.war.session;

import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.route.RoutePass;
import com.kniazkov.war.ai.route.RouteQuery;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.movement.RouteForecast;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import com.kniazkov.war.rules.movement.RouteForecast.Status;
import com.kniazkov.war.rules.movement.RouteForecast.Visit;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Контроль P03 по настоящим MoveTo и Go, с отдельным остатком каждого участника. */
final class RoutePredictionTest {
    private static final Cell START = Orders.FIELD;
    private static final Cell TARGET = new Cell(16, 10);

    @Test
    void p031FivePlainStepsSpendTenOfTwelvePoints() {
        var actor = Orders.world().troops().add(TYPES.spearman(), Side.RED, START);
        var game = Orders.start(actor.state());
        var target = new Cell(15, 10);
        var forecast = compare(game, target, actor.id());
        assertEquals(5, forecast.path().size());
        assertEquals(0, forecast.arrival().orElseThrow().round());
        assertEquals(2, forecast.lastStep().orElseThrow().after().get(actor.id()));
        assertEquals(Action.ENTER, forecast.lastStep().orElseThrow().action());
    }

    @Test
    void usesIndividualForestHillSwampBridgeAndRoadPricesAcrossRounds() {
        var map = corridor().terrain(new Cell(11, 10), Terrain.FOREST)
                .terrain(new Cell(12, 10), Terrain.HILLS).terrain(new Cell(13, 10), Terrain.SWAMP)
                .terrain(new Cell(14, 10), Terrain.RIVER).bridge(new Cell(14, 10)).road(new Cell(15, 10)).build();
        var orc = new WorldState(map, Orders.castles()).troops().add(TYPES.orc(), Side.RED, START);
        var archer = orc.state().troops().add(TYPES.archer(), Side.RED, START);
        var cavalry = archer.state().troops().add(TYPES.cavalry(), Side.RED, START);
        var game = Orders.start(cavalry.state());
        var forecast = compare(game, TARGET, orc.id(), archer.id(), cavalry.id());
        assertEquals(new Cell(14, 10), forecast.stops().getFirst().cell());
        assertEquals(Map.of(orc.id(), 1, archer.id(), 0, cavalry.id(), 5),
                forecast.stops().getFirst().remaining());
        assertEquals(Map.of(orc.id(), 9, archer.id(), 9, cavalry.id(), 17),
                forecast.lastStep().orElseThrow().after());
    }

    @Test
    void zeroReserveAndAnExpensiveFirstStepWaitForTheNextRound() {
        var target = new Cell(11, 10);
        var map = corridor().terrain(target, Terrain.FOREST).build();
        var force = new WorldState(map, Orders.castles()).troops().add(TYPES.spearman(), Side.RED, START);
        var base = Orders.start(force.state());
        for (int remaining : List.of(0, 5)) {
            var game = base.pickups().afterEvent(Side.RED, base.world().withRemainingMovement(force.id(), remaining),
                    List.of());
            var prediction = compare(game, target, force.id());
            assertEquals(START, prediction.stops().getFirst().cell());
            assertEquals(remaining, prediction.stops().getFirst().remaining().get(force.id()));
            assertEquals(1, prediction.arrival().orElseThrow().round());
            assertEquals(6, prediction.lastStep().orElseThrow().after().get(force.id()));
        }
    }

    @Test
    void stopsInTheActualStackAndRefillsWithItsMovementBonusBeforeContinuing() {
        var rest = new Cell(11, 10);
        var target = new Cell(12, 10);
        var map = corridor().terrain(target, Terrain.FOREST).build();
        var orc = new WorldState(map, Orders.castles()).troops().add(TYPES.orc(), Side.RED, START);
        var donor = orc.state().troops().add(TYPES.knight(), Side.RED, rest);
        var base = Orders.start(donor.state().withBonuses(donor.id(), List.of(Bonus.MOVEMENT)));
        var game = base.pickups().afterEvent(Side.RED, base.world().withRemainingMovement(orc.id(), 2), List.of());
        var forecast = compare(game, target, orc.id());
        assertEquals(rest, forecast.stops().getFirst().cell());
        assertEquals(0, forecast.stops().getFirst().remaining().get(orc.id()));
        assertEquals(18, forecast.lastStep().orElseThrow().after().get(orc.id()));
    }

    @Test
    void closedPassHasNoRouteAndAFullFriendlyTargetIsExplicitlyBlocked() {
        var map = corridor().build();
        var moving = new WorldState(map, Orders.castles()).troops().add(TYPES.cavalry(), Side.RED, START);
        var blocked = moving.state().troops().add(TYPES.spearman(), Side.BLUE, new Cell(13, 10));
        var game = Orders.start(blocked.state());
        var prediction = predict(game, START, TARGET, Set.of(moving.id()));
        assertEquals(Status.UNREACHABLE, prediction.status());
        Orders.reject(game, Side.RED, Orders.to(TARGET, moving.id()), RejectionReason.NO_ROUTE);
        var full = moving.state();
        var neighbor = new Cell(11, 10);
        for (int i = 0; i < 8; i++) {
            full = full.troops().add(TYPES.spearman(), Side.RED, neighbor).state();
        }
        var ready = Orders.start(full);
        var plan = predict(ready, START, neighbor, Set.of(moving.id()));
        assertEquals(Status.BLOCKED, plan.status());
        assertTrue(plan.lastStep().isEmpty());
        var stopped = Orders.apply(ready, Orders.to(neighbor, moving.id()));
        assertEquals(plan.arrival().orElseThrow().cell(), stopped.world().troops().location(moving.id()).orElseThrow());
    }

    @Test
    void recomputesAfterSeparatingTheMixedCompanyAtItsStop() {
        var forest = new Cell(11, 10);
        var map = corridor().terrain(forest, Terrain.FOREST).build();
        var first = new WorldState(map, Orders.castles()).troops().add(TYPES.spearman(), Side.RED, START);
        var second = first.state().troops().add(TYPES.archer(), Side.RED, START);
        var game = Orders.start(second.state());
        var moved = Orders.apply(game, Orders.to(forest, first.id(), second.id()));
        var full = predict(moved, forest, TARGET, Set.of(first.id(), second.id()));
        var archer = predict(moved, forest, TARGET, Set.of(second.id()));
        assertEquals(1, full.arrival().orElseThrow().round());
        assertEquals(1, archer.arrival().orElseThrow().round());
        assertFalse(full.stops().getFirst().cell().equals(archer.stops().getFirst().cell()));
        var recalculated = compare(moved, TARGET, second.id());
        assertEquals(archer, recalculated);
    }

    @Test
    void attackLastStepIsSeparateAndRequiresTwoMorePoints() {
        var target = new Cell(12, 10);
        var force = Orders.world().troops().add(TYPES.cavalry(), Side.RED, START);
        var enemy = force.state().troops().add(TYPES.spearman(), Side.BLUE, target);
        var base = Orders.start(enemy.state());
        var game = base.pickups().afterEvent(Side.RED, base.world().withRemainingMovement(force.id(), 2), List.of());
        var prediction = predict(game, START, target, Set.of(force.id()));
        assertEquals(Action.ATTACK, prediction.lastStep().orElseThrow().action());
        assertEquals(1, prediction.arrival().orElseThrow().round());
        assertEquals(18, prediction.lastStep().orElseThrow().after().get(force.id()));
        var approaching = Orders.apply(game, Orders.to(target, force.id()));
        assertVisit(approaching, prediction.stops().getFirst(), Set.of(force.id()));
        var red = nextRound(approaching);
        var waiting = Orders.apply(red, Go.INSTANCE);
        assertVisit(waiting, prediction.arrival().orElseThrow(), Set.of(force.id()));
        assertTrue(waiting.world().snapshot().orders().orderOf(force.id()).orElseThrow().goal().awaiting());
    }

    @Test
    void visibleBagMarksAnInRoundPauseBeforeFurtherForecast() {
        var site = new Cell(11, 10);
        var target = new Cell(12, 10);
        var first = new WorldState(corridor().build(), Orders.castles()).troops().add(TYPES.knight(), Side.RED, START);
        var donor = first.state().troops().add(TYPES.knight(), Side.RED, site);
        var game = Orders.start(donor.state().withBonuses(donor.id(), List.of(Bonus.FLIGHT)).removeUnit(donor.id()));
        var forecast = predict(game, START, target, Set.of(first.id()));
        var waiting = Orders.apply(game, Orders.to(target, first.id()));
        assertEquals(1, forecast.pauses().size());
        assertVisit(waiting, forecast.pauses().getFirst(), Set.of(first.id()));
        var continued = Orders.apply(waiting, BonusCommand.Answer.CLOSE);
        assertVisit(continued, forecast.arrival().orElseThrow(), Set.of(first.id()));
    }

    static RouteForecast predict(GameState game, Cell origin, Cell target, Set<UnitId> ids) {
        var player = new SessionPosition(game).forPlayer(Side.RED);
        var graph = new PassRequest<>(player.key(), player).run(PositionGraphPass.INSTANCE)
                .valueFor(player.key()).orElseThrow();
        var query = new RouteQuery(graph.facts(), origin, target, ids, List.of());
        return new PassRequest<>(graph.key(), query).run(RoutePass.INSTANCE).valueFor(graph.key()).orElseThrow();
    }

    static RouteForecast compare(GameState game, Cell target, UnitId... members) {
        var ids = Set.of(members);
        var origin = game.world().troops().location(members[0]).orElseThrow();
        var original = game.snapshot();
        var forecast = predict(game, origin, target, ids);
        assertEquals(forecast, predict(game, origin, target, ids));
        assertSame(original, game.snapshot());
        assertEquals(Status.REACHED, forecast.status());
        var path = new ArrayList<Cell>();
        var execution = CommandExecutor.INSTANCE.execute(game, Side.RED, Orders.to(target, members));
        assertEquals(CommandResult.Applied.INSTANCE, execution.result());
        var current = execution.state();
        append(path, execution.events());
        for (var stop : forecast.stops()) {
            assertVisit(current, stop, ids);
            current = nextRound(current);
            var resumed = CommandExecutor.INSTANCE.execute(current, Side.RED, Go.INSTANCE);
            assertEquals(CommandResult.Applied.INSTANCE, resumed.result());
            append(path, resumed.events());
            current = resumed.state();
        }
        assertVisit(current, forecast.arrival().orElseThrow(), ids);
        assertEquals(forecast.path(), path);
        return forecast;
    }

    private static void append(List<Cell> path, List<MoveEvent> events) {
        events.stream().filter(MoveEvent.Walk.class::isInstance).map(MoveEvent.Walk.class::cast)
                .forEach(walk -> path.addAll(walk.steps()));
    }

    private static void assertVisit(GameState game, Visit predicted, Set<UnitId> ids) {
        Map<UnitId, Integer> actual = new HashMap<>();
        for (var id : ids) {
            assertEquals(predicted.cell(), game.world().troops().location(id).orElseThrow());
            actual.put(id, game.world().unit(id).orElseThrow().remainingMovement());
        }
        assertEquals(predicted.remaining(), actual);
    }

    private static GameState nextRound(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }

    private static WorldMapBuilder corridor() {
        var map = Orders.map();
        for (int x = 9; x <= 17; x++) {
            map.terrain(new Cell(x, 9), Terrain.MOUNTAINS).terrain(new Cell(x, 11), Terrain.MOUNTAINS);
        }
        return map.terrain(new Cell(9, 10), Terrain.MOUNTAINS).terrain(new Cell(17, 10), Terrain.MOUNTAINS);
    }
}
