package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимый исходный oracle и локальные ограничения настоящей топологии. */
class ShorelineTest {
    @Test
    void actualSeedAndResultIndependentOfRegionOrderAndTrueEdge() {
        for (int size : List.of(64, 128, 256)) {
            var topology = ShoreBaseTest.topology(size);
            var line = new Shoreline(topology);
            int seam = size / 2 * 36;
            var whole = new ShorePlan(seam - 66, seam - 59, seam + 67, seam + 68);
            var field = line.sample(whole);
            var cuts = List.of(new ShorePlan(whole.left(), whole.top(), seam + 7, seam - 5),
                    new ShorePlan(seam + 7, whole.top(), whole.right(), seam - 5),
                    new ShorePlan(whole.left(), seam - 5, seam + 7, whole.bottom()),
                    new ShorePlan(seam + 7, seam - 5, whole.right(), whole.bottom()));
            for (var cut : cuts.reversed()) {
                compare(field, line.sample(cut));
            }
            for (var cut : cuts) {
                compare(field, new Shoreline(topology).sample(cut));
            }
            var edge = line.sample(new ShorePlan(-14, -13, 66, 72));
            compare(edge, line.sample(new ShorePlan(-14, -13, -5, 72)));
            compare(edge, line.sample(new ShorePlan(-5, -13, 66, 72)));
            for (int y = -13; y < 72; y++) {
                assertEquals(edge.distance(-3, y), edge.distance(-14, y));
                assertEquals(edge.base().wood(-3, y), edge.base().wood(-14, y));
            }
        }
    }

    @Test
    void everyCentreAndCardinalSameSideCorridorSurvivesAllNineCharts() {
        for (var chart : ShoreOracleFixtures.cases()) {
            var source = chart.source();
            var field = new Shoreline(source, 84615).sample(new ShorePlan(-3, -3, 580, 364));
            for (int row = 0; row < source.rows(); row++) {
                for (int col = 0; col < source.columns(); col++) {
                    int x = col * 36 + 18;
                    int y = row * 36 + 18;
                    int sign = sign(source, col, row);
                    assertTrue(sign * field.distance(x, y) >= 1);
                    verifyCorridors(source, field, col, row);
                }
            }
        }
    }

    private static void verifyCorridors(ShoreSource source, ShoreField field, int col, int row) {
        int x = col * 36 + 18;
        int y = row * 36 + 18;
        int sign = sign(source, col, row);
        // Устья являются единственным исключением для сухого рукава у RIVER.
        if (col + 1 < source.columns() && connected(source, col, row, col + 1, row)) {
            verifyHorizontal(field, x, y, sign);
        }
        if (row + 1 < source.rows() && connected(source, col, row, col, row + 1)) {
            verifyVertical(field, x, y, sign);
        }
    }

    private static boolean connected(ShoreSource source, int col, int row, int otherCol, int otherRow) {
        return sign(source, col, row) == sign(source, otherCol, otherRow)
                && !river(source, col, row) && !river(source, otherCol, otherRow);
    }

    private static void verifyHorizontal(ShoreField field, int x, int y, int sign) {
        for (int dx = 0; dx <= 36; dx++) {
            for (int offset = -4; offset <= 4; offset++) {
                assertTrue(sign * field.distance(x + dx, y + offset) >= 1);
            }
        }
    }

    private static void verifyVertical(ShoreField field, int x, int y, int sign) {
        for (int dy = 0; dy <= 36; dy++) {
            for (int offset = -4; offset <= 4; offset++) {
                assertTrue(sign * field.distance(x + offset, y + dy) >= 1);
            }
        }
    }

    @Test
    void isolatedPondIslandAndDiagonalHaveDistinctProtectedCentresAndPointContact() {
        var source = new ShoreSource(2, 2, (x, y) -> x == y ? Terrain.WATER : Terrain.PLAIN);
        var line = new Shoreline(source, 231);
        var field = line.sample(new ShorePlan(0, 0, 73, 73));
        assertEquals(ShoreField.Side.WATER, field.side(18, 18));
        assertEquals(ShoreField.Side.LAND, field.side(54, 18));
        assertEquals(ShoreField.Side.WATER, field.side(54, 54));
        assertEquals(ShoreField.Side.LAND, field.side(18, 54));
        for (int offset = -4; offset <= 4; offset++) {
            assertEquals(ShoreField.Side.EDGE, field.side(36 + offset, 36));
            assertEquals(ShoreField.Side.EDGE, field.side(36, 36 + offset));
        }
        assertEquals(ShoreField.Side.WATER, field.side(35, 35));
        assertEquals(ShoreField.Side.LAND, field.side(37, 35));
        assertEquals(ShoreField.Side.LAND, field.side(35, 37));
        assertEquals(ShoreField.Side.WATER, field.side(37, 37));
        assertEquals(field.distance(35, 35), field.distance(35.4, 34.6));
        assertThrows(IndexOutOfBoundsException.class, () -> field.side(73, 0));
        assertThrows(IllegalArgumentException.class, () -> field.side(Double.NaN, 0));
    }

    @Test
    void realMouthsOpenAcrossAllFourDirectionsButKeepRiverCentresDistinct() {
        var builder = new WorldMapBuilder(64).terrain(new Cell(4, 4), Terrain.WATER);
        for (var cell : List.of(new Cell(3, 4), new Cell(5, 4), new Cell(4, 3), new Cell(4, 5))) {
            builder.terrain(cell, Terrain.RIVER);
        }
        var map = builder.build();
        var topology = new WaterTopology(new LandscapeGeometry(map));
        var field = new Shoreline(topology).sample(new ShorePlan(100, 100, 230, 230));
        int center = 4 * 36 + 18;
        for (int offset = -4; offset <= 4; offset++) {
            for (int step = -24; step <= 24; step++) {
                assertTrue(field.distance(center + step, center + offset) >= 1);
                assertTrue(field.distance(center + offset, center + step) >= 1);
            }
        }
        assertEquals(4, topology.mouthCount());
        for (var cell : List.of(new Cell(3, 4), new Cell(5, 4), new Cell(4, 3), new Cell(4, 5))) {
            assertEquals(ShoreField.Side.LAND, field.side(cell.x() * 36 + 18, cell.y() * 36 + 18));
            assertEquals(Terrain.RIVER, map.terrain(cell));
            assertFalse(topology.body(cell).isPresent());
        }
    }

    @Test
    void noWaterNoFalseShoreAndOpenSeaNoSyntheticWorldEdge() {
        for (Terrain type : List.of(Terrain.PLAIN, Terrain.RIVER, Terrain.WATER)) {
            var line = new Shoreline(new ShoreSource(2, 2, (x, y) -> type), 84615);
            var field = line.sample(new ShorePlan(-12, -12, 85, 85));
            for (int y = -12; y < 85; y++) {
                for (int x = -12; x < 85; x++) {
                    assertTrue((type == Terrain.WATER ? 1 : -1) * field.distance(x, y) > 100);
                }
            }
        }
    }

    @Test
    void repairChangesOnlyNarrowProtectedPointsAndRejectsImpossibleOriginalSign() {
        var cells = new ShoreCells(new ShoreSource(3, 3, (x, y) -> y == 1 ? Terrain.WATER : Terrain.PLAIN));
        var protection = new ShoreProtection(cells);
        assertEquals(1, protection.distance(36, 54, -20));
        assertEquals(-1, protection.distance(36, 18, 20));
        assertEquals(2.25, protection.distance(36, 54, 2.25));
        assertEquals(-2.25, protection.distance(36, 18, -2.25));
        assertEquals(9.75, protection.distance(36, 35, 9.75));
        assertEquals(-9.75, protection.distance(36, 36, -9.75));
    }

    @Test
    void actualOneCellStraitSpitPondAndIslandKeepTheirTopology() {
        var builder = new WorldMapBuilder(64);
        // Два озера, соединённые узким каналом, и узкая коса внутри нижнего.
        for (int y = 5; y <= 15; y++) {
            for (int x = 5; x <= 15; x++) {
                if (y <= 8 || y >= 12 || x == 10) {
                    builder.terrain(new Cell(x, y), Terrain.WATER);
                }
            }
        }
        builder.terrain(new Cell(7, 12), Terrain.PLAIN);
        builder.terrain(new Cell(7, 13), Terrain.PLAIN);
        builder.terrain(new Cell(7, 14), Terrain.PLAIN);
        builder.terrain(new Cell(13, 6), Terrain.PLAIN);
        builder.terrain(new Cell(20, 10), Terrain.WATER);
        var map = builder.build();
        var topology = new WaterTopology(new LandscapeGeometry(map));
        var field = new Shoreline(topology).sample(new ShorePlan(150, 150, 760, 580));
        for (int y = 8; y < 12; y++) {
            verifyVertical(field, 10 * 36 + 18, y * 36 + 18, 1);
        }
        for (int y = 11; y < 14; y++) {
            verifyVertical(field, 7 * 36 + 18, y * 36 + 18, -1);
        }
        assertEquals(ShoreField.Side.LAND, field.side(13 * 36 + 18, 6 * 36 + 18));
        assertEquals(ShoreField.Side.WATER, field.side(20 * 36 + 18, 10 * 36 + 18));
        assertEquals(2, topology.bodies().size());
    }

    @Test
    void arbitraryCropFullyOutsideWorldStillUsesSameInnerGuardAndWeights() {
        var source = ShoreOracleFixtures.cases().getFirst().source();
        var line = new Shoreline(source, 84615);
        var near = line.sample(new ShorePlan(-3, -3, 580, 364));
        var outside = line.sample(new ShorePlan(600, 400, 650, 450));
        for (int y = 400; y < 450; y++) {
            for (int x = 600; x < 650; x++) {
                assertEquals(near.distance(579, 363), outside.distance(x, y));
                assertEquals(near.base().distance(579, 363), outside.base().distance(x, y));
                assertEquals(near.base().stone(579, 363), outside.base().stone(x, y));
            }
        }
    }

    @Test
    void resultFreezesAndCancelledRequestCannotPublish() {
        var source = new ShoreSource(2, 2, (x, y) -> Terrain.PLAIN);
        var line = new Shoreline(source, 5);
        var plan = new ShorePlan(0, 0, 2, 2);
        var buffer = new ShoreFieldBuffer(plan);
        buffer.distance(0, 3f);
        var result = buffer.publish(new ShoreBase(source).sample(plan));
        assertEquals(3f, result.distance(0, 0));
        assertThrows(IllegalStateException.class, () -> buffer.distance(0, 6f));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> line.sample(plan));
        } finally {
            Thread.interrupted();
        }
    }

    private static boolean river(ShoreSource source, int col, int row) {
        return source.terrain(col, row) == Terrain.RIVER;
    }

    private static int sign(ShoreSource source, int col, int row) {
        return source.terrain(col, row) == Terrain.WATER ? 1 : -1;
    }

    private static void compare(ShoreField reference, ShoreField actual) {
        var plan = actual.plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                assertEquals(Float.floatToRawIntBits(reference.distance(x, y)),
                        Float.floatToRawIntBits(actual.distance(x, y)));
            }
        }
    }
}
