package com.kniazkov.war.session;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.castle.CastleSpec;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.state.castle.CastleState;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.List;
import java.util.Map;

import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;

/** Два берега, один узкий судоходный проход и замок в шаге от места высадки. */
final class Strait {
    static final Cell PORT = new Cell(5, 4);
    static final Cell BEACH = new Cell(12, 4);
    static final Cell CITY = new Cell(14, 3);

    private Strait() {
    }

    static WorldMapBuilder channel(int from, int last, int row) {
        var map = new WorldMapBuilder(64);
        for (int x = from; x <= last; x++) {
            for (int y = 0; y < 64; y++) {
                map.terrain(new Cell(x, y), y == row ? Terrain.WATER : Terrain.MOUNTAINS);
            }
        }
        return map;
    }

    static WorldState world() {
        return world(channel(PORT.x(), BEACH.x(), PORT.y()));
    }

    static WorldState world(WorldMapBuilder map) {
        var port = new CastleSpec(40, List.of(TYPES.archer(), TYPES.ship()));
        map.place(new MapObject(MapObject.Type.CASTLE, HOME));
        map.place(new MapObject(MapObject.Type.CASTLE, CITY));
        return new WorldState(map.build(), Map.of(HOME, CastleState.starting(port, Side.RED),
                CITY, Orders.castles().get(Orders.ENEMY)));
    }

    static PlayerPosition view(GameState game) {
        return new SessionPosition(game).forPlayer(Side.RED);
    }
}
