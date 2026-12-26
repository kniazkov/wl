package com.kniazkov.war.ai.strength;

import com.kniazkov.war.ai.ferry.AssaultPass;
import com.kniazkov.war.ai.ferry.AssaultQuery;
import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** P08 и P12 должны совпадать с расчётом каждого срока прежним одиночным P07. */
final class ArmyTimingParityTest {
    private static final Cell RED = new Cell(3, 5);
    private static final Cell BLUE = new Cell(14, 5);
    private static final Cell CYAN = new Cell(25, 5);
    private static final Map<Side, Cell> CITIES = Map.of(Side.RED, RED, Side.BLUE, BLUE, Side.CYAN, CYAN);
    private static final UnitCatalog TYPES = UnitCatalog.V1;

    @Test
    void completeArmyReportAndRoundStrengthMatchSingleTargetOracle() {
        for (int size : List.of(64, 128)) {
            var game = world(size);
            var current = new SessionPosition(game);
            for (var side : Side.values()) {
                if (CITIES.containsKey(side)) {
                    var graph = new PositionGraph(current.forPlayer(side));
                    var expected = oracle(graph);
                    var actual = ArmyPositionPass.INSTANCE.analyze(graph);
                    assertEquals(expected, actual);
                    assertEquals(SideStrengthPass.INSTANCE.evaluate(graph, expected),
                            SideStrengthPass.INSTANCE.analyze(graph));
                }
            }
        }
    }

    private static ArmyStrengthReport oracle(PositionGraph graph) {
        var fighters = new ArrayList<FighterTiming>();
        for (var side : Side.values()) {
            if (CITIES.containsKey(side)) {
                var view = new ArmyPerspective(graph.facts(), side);
                for (var origin : view.ownStackCells()) {
                    for (var unit : view.ownStack(origin).orElseThrow().units()) {
                        fighters.add(new FighterTiming(side, view.reference(unit.id()), origin, unit.strength(),
                                targets(view, origin, unit)));
                    }
                }
            }
        }
        return ArmyStrengthPass.INSTANCE.analyze(new ArmyStrengthInput(CITIES.keySet(), fighters,
                ArmyStrengthInput.DEFAULT_HALF_LIFE));
    }

    private static List<TargetTiming> targets(ArmyPerspective view, Cell origin, Unit unit) {
        return CITIES.entrySet().stream().filter(entry -> entry.getKey() != view.observer()).map(entry ->
                new TargetTiming(entry.getValue(), entry.getKey(), AssaultPass.INSTANCE.analyze(
                        new AssaultQuery(view, origin, Set.of(unit.id()), entry.getValue(),
                                AssaultQuery.Moment.FULL_TURN, Set.of())).time())).toList();
    }

    private static GameState world(int size) {
        var map = new WorldMapBuilder(size);
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                map.terrain(new Cell(x, y), y >= 4 && y <= 7 && x <= 28 ? Terrain.PLAIN : Terrain.MOUNTAINS);
            }
        }
        CITIES.values().forEach(cell -> map.place(new MapObject(MapObject.Type.CASTLE, cell)));
        var spec = new CastleSpec(35, List.of(TYPES.spearman()));
        var world = new WorldState(map.build(), Map.of(RED, CastleState.starting(spec, Side.RED),
                BLUE, CastleState.starting(spec, Side.BLUE), CYAN, CastleState.starting(spec, Side.CYAN)));
        var first = world.troops().add(TYPES.knight(), Side.RED, RED);
        var second = first.state().withBonuses(first.id(), List.of(Bonus.MOVEMENT)).troops()
                .add(TYPES.archer(), Side.BLUE, BLUE);
        var third = second.state().troops().add(TYPES.spearman(), Side.CYAN, CYAN);
        return GameState.start(third.state(), Side.RED, 19);
    }
}
