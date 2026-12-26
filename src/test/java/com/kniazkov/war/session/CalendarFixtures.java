package com.kniazkov.war.session;

import com.kniazkov.war.ai.economy.CalendarBranch;
import com.kniazkov.war.ai.economy.CalendarEvent;
import com.kniazkov.war.ai.economy.CalendarMoment;
import com.kniazkov.war.ai.economy.CalendarAction;
import com.kniazkov.war.ai.economy.CalendarPass;
import com.kniazkov.war.ai.economy.CalendarQuery;
import com.kniazkov.war.ai.economy.CalendarReport;
import com.kniazkov.war.ai.economy.CalendarResult;
import com.kniazkov.war.ai.economy.CalendarStep;
import com.kniazkov.war.ai.economy.FighterId;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static com.kniazkov.war.session.Orders.TYPES;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Общие проверки P11 на действующих замках и обычных фазах ядра. */
final class CalendarFixtures {
    static final Cell A = new Cell(5, 10);
    static final Cell B = new Cell(15, 10);
    static final Cell ENEMY = new Cell(30, 30);
    static final int ROUND = 20;

    private CalendarFixtures() {
    }

    static WorldMapBuilder map() {
        return new WorldMapBuilder(64).place(new MapObject(MapObject.Type.CASTLE, A))
                .place(new MapObject(MapObject.Type.CASTLE, B))
                .place(new MapObject(MapObject.Type.CASTLE, ENEMY));
    }

    static WorldState world(WorldMapBuilder map) {
        var spec = new CastleSpec(35, List.of(TYPES.spearman(), TYPES.catapult(), TYPES.griffin()));
        return new WorldState(map.build(), Map.of(A, CastleState.starting(spec, Side.RED),
                B, CastleState.starting(spec, Side.RED), ENEMY, CastleState.starting(spec, Side.BLUE)));
    }

    static WorldState world() {
        return world(map());
    }

    static WorldState add(WorldState world, UnitType type, int count, Cell cell) {
        var next = world;
        for (int i = 0; i < count; i++) {
            next = next.troops().add(type, Side.RED, cell).state();
        }
        return next;
    }

    static GameState game(WorldState world, long gold) {
        var started = Orders.start(world);
        var actual = started.world().economy().of(Side.RED).gold();
        var funded = actual > gold ? started.world().economy().spend(Side.RED, actual - gold)
                : started.world().economy().credit(Side.RED, gold - actual);
        return DefenseFixtures.at(started, funded, ROUND, Side.RED);
    }

    static PositionGraph graph(GameState game, Side observer) {
        return PositionGraphPass.INSTANCE.analyze(new SessionPosition(game).forPlayer(observer));
    }

    static CalendarEvent event(String id, int round, CalendarAction action) {
        return new CalendarEvent(id, new CalendarMoment(round, CalendarMoment.Phase.ORDERS, Side.RED), action);
    }

    static CalendarBranch branch(String name, CalendarEvent... events) {
        return new CalendarBranch(name, List.of(events), Map.of());
    }

    static FighterId known(UnitId id) {
        return new FighterId.Known(new FighterRef.Own(id));
    }

    static CalendarReport report(GameState game, int last, CalendarBranch... branches) {
        var input = new CalendarQuery(graph(game, Side.RED), Side.RED, last, List.of(), List.of(branches),
                Optional.empty());
        return report(game, input);
    }

    static CalendarReport report(GameState game, CalendarQuery input) {
        var snapshot = game.snapshot();
        var request = new PassRequest<>(input.graph().key(), input);
        var result = request.run(CalendarPass.INSTANCE).valueFor(input.graph().key()).orElseThrow();
        assertEquals(result, request.run(CalendarPass.INSTANCE).valueFor(input.graph().key()).orElseThrow());
        assertEquals(snapshot, game.snapshot());
        return result;
    }

    static CalendarStep step(CalendarResult result, int round, CalendarStep.Phase phase) {
        return result.steps().stream().filter(step -> step.round() == round && step.phase() == phase)
                .findFirst().orElseThrow();
    }

    static CalendarStep action(CalendarResult result, String event) {
        return result.steps().stream().filter(step -> step.event().filter(item -> item.id().equals(event)).isPresent())
                .findFirst().orElseThrow();
    }

    static WorldState compareTransition(WorldState before, CalendarResult result, int round) {
        var release = before.castles().finishProduction(round - 1);
        var production = step(result, round, CalendarStep.Phase.PRODUCTION);
        assertEquals(release.releases(), production.releases());
        assertEquals(release.state().economy().current(Side.RED), production.budget());
        var tax = step(result, round, CalendarStep.Phase.TAX);
        assertEquals(before.economy().of(Side.RED).gold() + production.budget().taxes(), tax.gold());
        assertEquals(before.economy().of(Side.RED).productionBlocked(), tax.productionBlocked());
        var paid = release.state().economy().settle(Side.RED, new Random(35));
        var payroll = step(result, round, CalendarStep.Phase.PAYROLL);
        compareState(paid.state(), payroll);
        assertEquals(paid.losses().stream().map(item -> item.type()).sorted(
                        java.util.Comparator.comparing(UnitType::code)).toList(),
                payroll.payment().orElseThrow().losses().stream().map(item -> item.fighter().type())
                        .sorted(java.util.Comparator.comparing(UnitType::code)).toList());
        return paid.state();
    }

    static void compareState(WorldState world, CalendarStep forecast) {
        assertEquals(world.economy().of(Side.RED).gold(), forecast.gold());
        assertEquals(world.economy().of(Side.RED).productionBlocked(), forecast.productionBlocked());
        assertEquals(world.economy().current(Side.RED), forecast.budget());
        var castles = world.snapshot().deployment().castlesOf(Side.RED);
        assertEquals(Set.copyOf(castles), forecast.towns().stream().map(town -> town.cell())
                .collect(Collectors.toSet()));
        forecast.towns().forEach(town -> assertEquals(world.castles().at(town.cell()).order(), town.order()));
    }
}
