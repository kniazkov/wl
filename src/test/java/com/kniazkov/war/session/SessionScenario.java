package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Два воина красных на одной клетке с независимыми маршрутами. */
final class SessionScenario {
    static final Cell FIELD = new Cell(5, 5);

    private SessionScenario() {
    }

    static GameState orders(Side human) {
        var home = new Cell(3, 3);
        var enemy = new Cell(30, 30);
        var map = new WorldMapBuilder(64)
                .place(new MapObject(MapObject.Type.CASTLE, home))
                .place(new MapObject(MapObject.Type.CASTLE, enemy))
                .build();
        var units = GameRules.current().units();
        var spec = new CastleSpec(35, List.of(units.spearman()));
        var world = new WorldState(map, Map.of(home, CastleState.starting(spec, Side.RED),
                enemy, CastleState.starting(spec, Side.BLUE)));
        var spearman = world.troops().add(units.spearman(), Side.RED, FIELD);
        var archer = spearman.state().troops().add(units.archer(), Side.RED, FIELD);
        var assigned = archer.state().troops()
                .assign(Side.RED, Set.of(spearman.id()), List.of(new Cell(4, 5)))
                .troops().assign(Side.RED, Set.of(archer.id()), List.of(new Cell(6, 5)));
        return GameState.start(assigned, human, 17).settle(Side.RED).settle(Side.BLUE)
                .refreshMovement().finishAssessment(human == Side.RED ? Side.BLUE : Side.RED);
    }
}
