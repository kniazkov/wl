package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Русло не разрушает кардинальные связи и старую морскую географию. */
final class RiverPerspectiveFieldTest {
    @Test
    void allPrototypeCentersLinksAndMouthsStayWet() {
        for (int mode = 0; mode < 3; mode++) {
            var map = RiverCases.reference(mode);
            var geometry = RiverCases.geometry(map);
            var area = new RiverLandscapeField(geometry).region(new ShorePlan(0, 0, 577, 361));
            for (int y = 0; y < 9; y++) {
                for (int x = 0; x < 15; x++) {
                    verifyCell(geometry.topology(), new Cell(x, y), area);
                }
            }
        }
    }

    private static void verifyCell(RiverTopology graph, Cell cell, RiverField area) {
        if (!graph.river(cell)) {
            return;
        }
        int x = cell.x() * 36 + 18;
        int y = cell.y() * 36 + 18;
        assertTrue(area.sample(x, y).wet());
        for (var d : graph.connections(cell)) {
            for (int k = 0; k <= 18; k++) {
                assertTrue(area.sample(x + k * d.dx(), y + k * d.dy()).wet());
            }
        }
        for (var d : graph.mouths(cell)) {
            for (int k = 0; k <= 24; k++) {
                assertTrue(area.sample(x + k * d.dx(), y + k * d.dy()).wet());
            }
        }
    }

    @Test
    void bridgesConfluenceDiagonalAndWideMouthStayProtected() {
        var map = RiverCases.mixed().build();
        var geometry = RiverCases.geometry(map);
        var field = new RiverLandscapeField(geometry);
        var plan = new ShorePlan(10 * 36, 8 * 36, 43 * 36, 43 * 36);
        var area = field.region(plan);
        for (int y = 9; y <= 42; y++) {
            for (int x = 12; x <= 42; x++) {
                verifyCell(geometry.topology(), new Cell(x, y), area);
            }
        }
        assertFalse(area.sample(41 * 36, 41 * 36).wet());
        assertTrue(area.sample(31 * 36, 13 * 36 + 18).wet());
        assertTrue(map.hasBridge(new Cell(30, 12)));
        assertTrue(area.sample(30 * 36 + 18, 12 * 36 + 18).wet());
        assertTrue(area.sample(31 * 36 + 18, 12 * 36 + 18).wet());
    }

    @Test
    void noRiverKeepsShoreExactAndCancellationPreservesInterrupt() {
        var b = new WorldMapBuilder(64);
        for (int x = 5; x < 10; x++) {
            b.terrain(new Cell(x, 5), Terrain.WATER);
        }
        WorldMap map = b.build();
        var g = RiverCases.geometry(map);
        var field = new RiverLandscapeField(g);
        var plan = new ShorePlan(120, 140, 400, 240);
        var before = new Shoreline(new WaterTopology(g.topology().geography())).sample(plan);
        var after = field.region(plan);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                assertEquals(before.distance(x, y), after.sample(x, y).distance());
            }
        }
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> new RiverPerspective(g));
            assertThrows(CancellationException.class, () -> field.region(plan));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }
}
