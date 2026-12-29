package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Контракт графа и разрешение неоднозначной ширины. */
final class RiverTopologyTest {
    @Test
    void turnsAndLongTributariesStaySingleButBothWidthsRecognized() {
        var b = RiverCases.river(new WorldMapBuilder(64), 3, 2, 3, 3, 4, 3, 7, 1, 7, 2, 7, 3, 8, 2,
                9, 2, 12, 1, 12, 2, 12, 3, 13, 2, 20, 1, 20, 2, 21, 2, 20, 3, 21, 3, 20, 4);
        var graph = RiverCases.geometry(b.build()).topology();
        assertTrue(graph.partner(new Cell(3, 3)).isEmpty());
        assertEquals(List.of(Direction.NORTH, Direction.EAST), graph.connections(new Cell(3, 3)));
        assertTrue(graph.partner(new Cell(7, 2)).isEmpty());
        assertEquals(3, graph.connections(new Cell(7, 2)).size());
        assertEquals(new Cell(13, 2), graph.partner(new Cell(12, 2)).orElseThrow());
        assertEquals(new Cell(21, 2), graph.partner(new Cell(20, 2)).orElseThrow());
        assertEquals(new Cell(21, 3), graph.partner(new Cell(20, 3)).orElseThrow());
    }

    @Test
    void diagonalWaterAndBridgesNeverChangeCardinalLinks() {
        var map = RiverCases.mixed().build();
        var graph = new RiverTopology(new LandscapeGeometry(map));
        assertTrue(graph.connections(new Cell(40, 40)).isEmpty());
        assertTrue(graph.connections(new Cell(41, 41)).isEmpty());
        assertFalse(graph.river(new Cell(31, 17)));
        assertEquals(List.of(Direction.SOUTH), graph.mouths(new Cell(30, 16)));
        assertTrue(graph.river(new Cell(31, 12)));
        assertTrue(graph.geography().hasBridge(new Cell(31, 12)));
        assertEquals(List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST), graph.connections(new Cell(31, 12)));
        assertFalse(graph.river(new Cell(-1, 0)));
        assertEquals(64L * 64 * 5, graph.bytes());
    }

    @Test
    void ambiguousSquareStableAndMultipleMouthsAndCyclesTerminate() {
        var b = RiverCases.river(new WorldMapBuilder(64), 1, 1, 2, 1, 1, 2, 2, 2, 9, 9,
                15, 15, 15, 16, 16, 15, 16, 16);
        for (var cell : List.of(new Cell(9, 8), new Cell(8, 9), new Cell(10, 9), new Cell(9, 10))) {
            b.terrain(cell, Terrain.WATER);
        }
        var graph = RiverCases.geometry(b.build()).topology();
        assertEquals(new Cell(2, 1), graph.partner(new Cell(1, 1)).orElseThrow());
        assertEquals(new Cell(2, 2), graph.partner(new Cell(1, 2)).orElseThrow());
        assertEquals(4, graph.mouths(new Cell(9, 9)).size());
        assertTrue(graph.connections(new Cell(9, 9)).isEmpty());
        assertTrue(graph.partner(new Cell(9, 9)).isEmpty());
        var empty = RiverCases.geometry(new WorldMapBuilder(64).build());
        assertFalse(empty.topology().hasRiver());
        assertFalse(empty.sample(18, 18).wet());
    }
}
