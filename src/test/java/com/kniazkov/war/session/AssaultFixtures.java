package com.kniazkov.war.session;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultPlan;
import com.kniazkov.war.ai.ferry.AssaultPlans;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.ferry.AssaultStep;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Go;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.movement.RouteForecast.Action;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Общий сценарий P07: прогноз использует лишь осмотр, каждый шаг затем проверяет ядро. */
final class AssaultFixtures {
    private AssaultFixtures() {
    }

    static WorldMapBuilder mountains(Cell enemy) {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        castle(map, Orders.HOME);
        castle(map, enemy);
        return map;
    }

    private static void castle(WorldMapBuilder map, Cell origin) {
        for (int x = 0; x < 2; x++) {
            for (int y = 0; y < 2; y++) {
                map.terrain(new Cell(origin.x() + x, origin.y() + y), Terrain.PLAIN);
            }
        }
        map.place(new MapObject(MapObject.Type.CASTLE, origin));
    }

    static WorldState world(WorldMapBuilder builder, Cell enemy) {
        return new WorldState(builder.build(), Map.of(Orders.HOME, Orders.castles().get(Orders.HOME),
                enemy, Orders.castles().get(Orders.ENEMY)));
    }

    static AssaultPlans plan(GameState game, Set<UnitId> group, Cell target, Moment moment, Set<UnitId> excluded) {
        var position = Strait.view(game);
        var graph = PositionGraphPass.INSTANCE.analyze(position);
        var from = game.world().troops().location(group.iterator().next()).orElseThrow();
        var query = new AssaultQuery(graph.facts(), from, group, target, moment, excluded);
        var request = new PassRequest<>(graph.key(), query);
        var before = game.snapshot();
        var result = request.run(AssaultPass.INSTANCE).valueFor(graph.key()).orElseThrow();
        assertEquals(result, request.run(AssaultPass.INSTANCE).valueFor(graph.key()).orElseThrow());
        assertEquals(before, game.snapshot());
        return result;
    }

    static GameState nextRound(GameState game) {
        var blue = Orders.apply(game, EndTurn.INSTANCE);
        return Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
    }

    static GameState run(GameState game, AssaultPlan plan, int first, int startingRound) {
        var current = game;
        int round = startingRound;
        for (var step : plan.steps().subList(first, plan.steps().size())) {
            while (round < step.round()) {
                current = nextRound(current);
                round++;
            }
            current = execute(current, step);
        }
        return current;
    }

    static GameState execute(GameState game, AssaultStep step) {
        if (step.action() == Action.ATTACK) {
            for (var id : step.members()) {
                assertEquals(step.from(), game.world().troops().location(id).orElseThrow());
                int before = game.world().unit(id).orElseThrow().remainingMovement();
                assertTrue(before >= 2);
                assertEquals(step.after().get(id), before - 2);
            }
            var waiting = Orders.apply(game, step.command());
            var order = waiting.world().snapshot().orders().orderOf(step.members().iterator().next());
            if (order.isPresent()) {
                assertTrue(order.orElseThrow().goal().awaiting());
                return Orders.apply(waiting, Go.INSTANCE);
            }
            // Пустой замок захватывается сразу, без дополнительного подтверждения.
            assertEquals(Side.RED, waiting.world().castles().at(step.to()).owner());
            for (var id : step.members()) {
                assertEquals(step.after().get(id), waiting.world().unit(id).orElseThrow().remainingMovement());
            }
            return waiting;
        }
        var arrived = Orders.apply(game, step.command());
        for (var id : step.members()) {
            assertEquals(step.to(), arrived.world().troops().location(id).orElseThrow());
            assertEquals(step.after().get(id), arrived.world().unit(id).orElseThrow().remainingMovement());
        }
        return arrived;
    }
}
