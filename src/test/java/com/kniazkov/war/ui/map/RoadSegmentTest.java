package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Отрисовка развилок и диагоналей без повторных штрихов и рамок. */
final class RoadSegmentTest {
    @Test
    void forkAtTheEdgeHasThreeArmsAndNoShortcuts() {
        var west = new Cell(0, 0);
        var center = new Cell(1, 0);
        var east = new Cell(2, 0);
        var south = new Cell(1, 1);
        var map = new WorldMapBuilder(64).road(west).road(center).road(east).road(south).build();
        assertEquals(List.of(new RoadSegment(west, center), new RoadSegment(center, east),
                new RoadSegment(center, south)), RoadSegment.on(map));
    }

    @Test
    void bothSlopesAndOneCellBetweenCastlesRemainVisible() {
        var left = new Cell(58, 62);
        var middle = new Cell(59, 63);
        var right = new Cell(60, 62);
        var alone = new Cell(63, 63);
        var map = new WorldMapBuilder(64).road(left).road(middle).road(right).road(alone).build();
        assertEquals(List.of(new RoadSegment(left, middle), new RoadSegment(right, middle),
                new RoadSegment(alone, alone)), RoadSegment.on(map));
    }

    @Test
    void fourCornersMeetAtOneCrossing() {
        var a = new Cell(62, 62);
        var b = new Cell(63, 62);
        var c = new Cell(62, 63);
        var d = new Cell(63, 63);
        var map = new WorldMapBuilder(64).road(a).road(b).road(c).road(d).build();
        assertEquals(List.of(new RoadSegment(a, d), new RoadSegment(b, c)), RoadSegment.on(map));
    }
}
