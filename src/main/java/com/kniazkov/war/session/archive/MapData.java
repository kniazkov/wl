package com.kniazkov.war.session.archive;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.engine.state.WorldState;
import java.util.HashMap;
import java.util.Map;

/** Постоянные данные одной партии, включая сведения, недоступные игрокам. */
record MapData(WorldMap map, GameRules rules, Map<Cell, CastleSpec> castles, Map<Cell, RuinsSpec> ruins) {
    MapData {
        castles = Map.copyOf(castles);
        ruins = Map.copyOf(ruins);
    }

    static MapData from(WorldState world) {
        var castles = new HashMap<Cell, CastleSpec>();
        var states = world.castles();
        for (var site : world.map().objects(MapObject.Type.CASTLE)) {
            castles.put(site.origin(), states.at(site.origin()).spec());
        }
        return new MapData(world.map(), world.rules(), castles, world.ruins().specs());
    }
}
