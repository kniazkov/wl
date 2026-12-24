package com.kniazkov.war.generation.content;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.MapObject.Type;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.unit.UnitCatalog;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** В пределах трёх шагов от четырёх клеток замка доступны ровно 60 клеток ровной местности. */
final class VicinityTest {
    private static final Cell CASTLE = new Cell(10, 10);

    @Test
    void quarterOfForestAndThreeQuartersOfPlainsCanBothApply() {
        var builder = surrounding(Terrain.FOREST);
        var area = Vicinity.around(builder.build(), CASTLE, Set.of(new Cell(7, 7)));
        assertEquals(new Vicinity(true, false, true), area);
        var town = new Town(CASTLE, false, false, false, area);
        assertEquals(84, town.weight(UnitCatalog.V1.archer()));
        assertEquals(24, town.weight(UnitCatalog.V1.cavalry()));
        assertEquals(22, town.weight(UnitCatalog.V1.orc()));
        var road = builder.road(new Cell(7, 7)).build();
        assertFalse(Vicinity.around(road, CASTLE, Set.of()).forest());
        assertTrue(Vicinity.around(road, CASTLE, Set.of(new Cell(14, 14))).forest());
    }

    @Test
    void aTempleDoesNotCountTowardsTerrainAndAMountainCutsOffTheControlPoint() {
        var builder = surrounding(Terrain.HILLS);
        builder.terrain(new Cell(7, 7), Terrain.SWAMP);
        assertTrue(Vicinity.around(builder.build(), CASTLE, Set.of()).rough());
        builder.place(new MapObject(Type.TEMPLE, new Cell(8, 7)));
        assertFalse(Vicinity.around(builder.build(), CASTLE, Set.of()).rough());
        for (int y = 7; y <= 14; y++) {
            builder.terrain(new Cell(13, y), Terrain.MOUNTAINS);
        }
        assertFalse(Vicinity.around(builder.build(), CASTLE, Set.of(new Cell(14, 12))).forest());
    }

    private WorldMapBuilder surrounding(Terrain type) {
        var builder = new WorldMapBuilder(64).place(new MapObject(Type.CASTLE, CASTLE));
        for (int i = 0; i < 15; i++) {
            builder.terrain(new Cell(7 + i % 8, 7 + i / 8), type);
        }
        return builder;
    }
}
