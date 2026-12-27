package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.RoadSegment;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RoadLine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainRoadsTest {
    @Test
    void actualSegmentsNearestPointTiesAndEmptyInput() {
        var a = new Cell(2, 2);
        var b = new Cell(4, 2);
        var map = new WorldMapBuilder(64).road(a).road(b).build();
        var geometry = new LandscapeGeometry(map);
        var segments = RoadSegment.on(map);
        var first = new MountainRoads(geometry, segments);
        var reversed = new ArrayList<RoadSegment>(segments);
        Collections.reverse(reversed);
        reversed.addAll(segments);
        var second = new MountainRoads(geometry, reversed);
        var expected = new MountainRoads.Nearest(90, 90, 36 * 36);
        assertEquals(expected, first.nearest(126, 90).orElseThrow());
        assertEquals(expected, second.nearest(126, 90).orElseThrow());
        assertEquals(2, second.count());
        assertEquals(73 * 73, first.nearest(90, 17).orElseThrow().squaredDistance());
        assertTrue(first.nearest(90, 16.99).isEmpty());
        assertTrue(new MountainRoads(geometry, List.of()).nearest(90, 90).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> new MountainRoads(geometry, List.of(new RoadSegment(a, b))));
    }

    @Test
    void diagonalPointAndDefensiveEndpointCopy() {
        var a = new Cell(2, 2);
        var b = new Cell(3, 3);
        var map = new WorldMapBuilder(64).road(a).road(b).build();
        var geometry = new LandscapeGeometry(map);
        var segment = new MutableRoad(a, b);
        var roads = new MountainRoads(geometry, List.of(segment));
        segment.from = new Cell(30, 30);
        segment.to = new Cell(31, 31);
        assertEquals(new MountainRoads.Nearest(108, 108, 648), roads.nearest(126, 90).orElseThrow());
        assertEquals(new MountainRoads(geometry, RoadSegment.on(map)).nearest(126, 90), roads.nearest(126, 90));
        assertTrue(roads.nearest(1080, 1080).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> roads.nearest(Double.NaN, 0));
    }

    @Test
    void nearbyRoadRaisesOnlyVisualFrontAndDoesNotCreateMountainNodes() {
        var rock = new Cell(5, 5);
        var road = new Cell(5, 4);
        var map = new WorldMapBuilder(64).terrain(rock, Terrain.MOUNTAINS).road(road).build();
        var geometry = new LandscapeGeometry(map);
        var bare = new MountainTerrain(geometry, List.of());
        var near = new MountainTerrain(geometry, RoadSegment.on(map));
        assertEquals(1, near.peakCount());
        assertEquals(0, near.saddleCount());
        assertEquals(bare.cones().size(), near.cones().size());
        assertTrue(near.cones().getFirst().height() > bare.cones().getFirst().height());
        assertTrue(near.cones().getFirst().y() < bare.cones().getFirst().y());
        assertTrue(near.cones().getFirst().radius() > bare.cones().getFirst().radius());
        assertEquals(Terrain.MOUNTAINS, map.terrain(rock));
        assertTrue(map.hasRoad(road));
    }

    private static final class MutableRoad implements RoadLine {
        private Cell from;
        private Cell to;

        MutableRoad(Cell from, Cell to) {
            this.from = from;
            this.to = to;
        }

        @Override
        public Cell from() {
            return from;
        }

        @Override
        public Cell to() {
            return to;
        }
    }
}
