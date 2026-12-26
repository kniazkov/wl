package com.kniazkov.war.session;

import com.kniazkov.war.ai.defense.AttackDeadline;
import com.kniazkov.war.ai.defense.DefensePass;
import com.kniazkov.war.ai.defense.DefenseQuery;
import com.kniazkov.war.ai.defense.DefenseReport;
import com.kniazkov.war.ai.defense.DefenseVariant;
import com.kniazkov.war.ai.defense.Reinforcement;
import com.kniazkov.war.ai.defense.Reserve;
import com.kniazkov.war.ai.defense.TurnMoment;
import com.kniazkov.war.ai.graph.PositionGraphPass;
import com.kniazkov.war.ai.pass.PassRequest;
import com.kniazkov.war.ai.strength.FighterRef;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.RoundMessages;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assertions;

import static com.kniazkov.war.session.Orders.TYPES;

/** Фиксированные позиции P09; движение выполняется обычными командами сеанса. */
final class DefenseFixtures {
    static final Cell WEST = new Cell(5, 10);
    static final Cell EAST = new Cell(15, 10);
    static final Cell RED = new Cell(3, 3);
    static final Cell BLACK = new Cell(30, 30);
    static final Cell RESERVE = new Cell(10, 10);
    static final Cell BRIDGE = new Cell(12, 10);

    private DefenseFixtures() {
    }

    static WorldMapBuilder map() {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        for (var castle : List.of(WEST, EAST, RED, BLACK)) {
            for (int x = 0; x < 2; x++) {
                for (int y = 0; y < 2; y++) {
                    map.terrain(new Cell(castle.x() + x, castle.y() + y), Terrain.PLAIN);
                }
            }
            map.place(new MapObject(MapObject.Type.CASTLE, castle));
        }
        return map;
    }

    static WorldState corridor() {
        var map = map();
        for (int x = 7; x < 15; x++) {
            map.terrain(new Cell(x, 10), Terrain.PLAIN);
        }
        map.terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE);
        return world(map);
    }

    static WorldState world(WorldMapBuilder map) {
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map.build(), Map.of(WEST, CastleState.starting(spec, Side.BLUE),
                EAST, CastleState.starting(spec, Side.BLUE), RED, CastleState.starting(spec, Side.RED),
                BLACK, CastleState.starting(spec, Side.BLACK)));
        return world.economy().credit(Side.BLACK, 2000);
    }

    static GameState at(WorldState world, int round, Side side) {
        var game = Orders.start(world);
        return at(game, game.world(), round, side);
    }

    static GameState at(GameState game, WorldState world, int round, Side side) {
        var saved = game.snapshot();
        var recruitment = saved.recruitment().keySet().stream().collect(Collectors.toMap(owner -> owner,
                owner -> new RecruitmentState(OptionalInt.empty(), 25, Optional.empty())));
        var snapshot = new GameSnapshot(world.snapshot(), TurnState.forSide(round, TurnPhase.ORDERS, side),
                Side.RED, RoundMessages.EMPTY, saved.random(), recruitment);
        return GameState.restore(world.map(), snapshot);
    }

    static GameState end(GameState game, Side side) {
        return Orders.advance(Orders.apply(game, side, EndTurn.INSTANCE));
    }

    static Reserve reserve(Cell cell, UnitId... ids) {
        return new Reserve(cell, Set.of(ids).stream().map(FighterRef.Own::new).collect(Collectors.toSet()));
    }

    static AttackDeadline deadline(Cell castle, int round, Side side) {
        return new AttackDeadline(castle, new TurnMoment(round, side));
    }

    static DefenseQuery query(GameState game, Side observer, List<AttackDeadline> attacks, Reserve... reserves) {
        var graph = PositionGraphPass.INSTANCE.analyze(new SessionPosition(game).forPlayer(observer));
        return new DefenseQuery(graph, Side.BLUE, attacks, List.of(reserves));
    }

    static DefenseReport report(GameState game, DefenseQuery query) {
        var before = game.snapshot();
        var request = new PassRequest<>(query.graph().key(), query);
        var result = request.run(DefensePass.INSTANCE).valueFor(query.graph().key()).orElseThrow();
        Assertions.assertEquals(result, request.run(DefensePass.INSTANCE).valueFor(query.graph().key()).orElseThrow());
        Assertions.assertEquals(before, game.snapshot());
        return result;
    }

    static Reinforcement option(DefenseReport report, Reserve reserve, AttackDeadline deadline) {
        return report.options().stream().filter(item -> item.reserve().equals(reserve)
                && item.deadline().equals(deadline)).findFirst().orElseThrow();
    }

    static Set<UnitId> ids(DefenseVariant variant, AttackDeadline deadline) {
        return variant.garrisons().stream().filter(item -> item.deadline().equals(deadline)).findFirst().orElseThrow()
                .defenders().stream().map(item -> ((FighterRef.Own) item.fighter()).id()).collect(Collectors.toSet());
    }

    static Set<UnitId> ids(GameState game, Cell castle) {
        return Set.copyOf(game.world().troops().stackAt(castle).orElseThrow().members());
    }
}
