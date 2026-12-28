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

/** Поле не зависит от камеры, размеров локального запроса и порядка работы блоков. */
class ShoreBaseTest {
    @Test
    void actualAllMapSizesHaveExactSplitAndReverseQueries() {
        for (int size : List.of(64, 128, 256)) {
            var base = new ShoreBase(topology(size));
            int seam = size / 2 * 36;
            var whole = new ShorePlan(seam - 71, seam - 65, seam + 69, seam + 73);
            var cuts = List.of(new ShorePlan(whole.left(), whole.top(), seam + 7, seam - 3),
                    new ShorePlan(seam + 7, whole.top(), whole.right(), seam - 3),
                    new ShorePlan(whole.left(), seam - 3, seam + 7, whole.bottom()),
                    new ShorePlan(seam + 7, seam - 3, whole.right(), whole.bottom()));
            var reference = base.sample(whole);
            for (var plan : cuts.reversed()) {
                compare(reference, base.sample(plan));
            }
            for (var plan : cuts) {
                compare(reference, base.sample(plan));
            }
            compare(reference, base.sample(whole));
            var edge = base.sample(new ShorePlan(-12, -9, 73, 68));
            compare(edge, base.sample(new ShorePlan(11, -9, 73, 68)));
            compare(edge, base.sample(new ShorePlan(-12, -9, 11, 68)));
        }
    }

    @Test
    void rectangularOracleSplitAtRealEdgesIsExactIncludingClampedOutsideSamples() {
        for (var chart : ShoreOracleFixtures.cases()) {
            var source = chart.source();
            var base = new ShoreBase(source);
            var whole = base.sample(new ShorePlan(-14, -13, 590, 377));
            var a = base.sample(new ShorePlan(-14, -13, 53, 47));
            var b = base.sample(new ShorePlan(547, 331, 590, 377));
            compare(whole, b);
            compare(whole, a);
            for (int y = -13; y < 377; y++) {
                for (int x : List.of(-14, -5, 581, 589)) {
                    same(whole, x, y, whole, source.x(x), source.y(y));
                }
            }
            for (int x = -14; x < 590; x++) {
                for (int y : List.of(-13, -5, 365, 376)) {
                    same(whole, x, y, whole, source.x(x), source.y(y));
                }
            }
        }
    }

    @Test
    void rawRectanglesHaveExactSignedDistanceAndRiverIsNotOpenWater() {
        var water = new Cell(3, 4);
        var river = new Cell(4, 4);
        var map = new WorldMapBuilder(64).terrain(water, Terrain.WATER)
                .terrain(river, Terrain.RIVER).bridge(river).build();
        var topology = new WaterTopology(new LandscapeGeometry(map));
        var sampler = new ShoreSampler(ShoreSource.of(topology));
        assertEquals(18f, sampler.distance(3 * 36 + 18, 4 * 36 + 18));
        assertEquals(-18f, sampler.distance(4 * 36 + 18, 4 * 36 + 18));
        assertEquals(Float.floatToRawIntBits(-0.0f), Float.floatToRawIntBits(sampler.distance(4 * 36, 4 * 36 + 18)));
        assertEquals((float) -Math.sqrt(2), sampler.distance(4 * 36 + 1, 5 * 36 + 1));
        assertEquals((float) -Math.sqrt(20000), sampler.distance(60 * 36, 60 * 36));
        assertTrue(topology.body(river).isEmpty());
        assertTrue(map.waterway(river));
        assertTrue(map.hasBridge(river));
        assertFalse(map.hasBridge(water));
    }

    @Test
    void dryAndAllSeaKeepOriginalCapAndNoArtificialBank() {
        var dry = new ShoreBase(new WaterTopology(new LandscapeGeometry(new WorldMapBuilder(64).build())));
        var land = dry.sample(new ShorePlan(-80, -70, -40, -30));
        var sea = new ShoreBase(new ShoreSource(16, 10, (x, y) -> Terrain.WATER));
        var water = sea.sample(new ShorePlan(600, 400, 680, 480));
        for (int y = land.plan().top(); y < land.plan().bottom(); y++) {
            for (int x = land.plan().left(); x < land.plan().right(); x++) {
                assertEquals((float) -Math.sqrt(20000), land.distance(x, y));
                assertEquals(0f, land.hill(x, y));
                assertEquals(0f, land.stone(x, y));
                assertEquals(0f, land.wood(x, y));
            }
        }
        assertEquals((float) Math.sqrt(20000), water.distance(620, 450));
        assertEquals(0f, water.hill(620, 450));
        assertThrows(IndexOutOfBoundsException.class, () -> water.distance(599, 450));
    }

    @Test
    void finiteHaloMatchesAllSixPassesAndStopsAtTrueGuard() {
        var source = ShoreSource.of(topology(64));
        var interior = ShoreWindow.of(new ShorePlan(100, 200, 180, 270), source);
        assertEquals(new ShoreWindow(66, 166, 214, 304), interior);
        var edge = ShoreWindow.of(new ShorePlan(-40, -9, 20, 14), source);
        assertEquals(new ShoreWindow(-4, -4, 54, 48), edge);
        assertEquals(34, ShorePlan.BLUR_HALO);
    }

    @Test
    void invalidPlansAndCancellationFailBeforePublishingAnyField() {
        assertThrows(IllegalArgumentException.class, () -> new ShorePlan(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ShorePlan(0, 0, ShorePlan.MAX_SIDE + 1, 1));
        var base = new ShoreBase(topology(64));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> base.sample(new ShorePlan(0, 0, 64, 64)));
        } finally {
            Thread.interrupted();
        }
    }

    static WaterTopology topology(int size) {
        var builder = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                builder.terrain(new Cell(x, y), terrain(Math.floorMod(x + 3 * y, 11)));
            }
        }
        return new WaterTopology(new LandscapeGeometry(builder.build()));
    }

    private static Terrain terrain(int pattern) {
        return switch (pattern) {
            case 0, 1, 2, 3 -> Terrain.WATER;
            case 4 -> Terrain.HILLS;
            case 5 -> Terrain.MOUNTAINS;
            case 6 -> Terrain.FOREST;
            case 7 -> Terrain.RIVER;
            default -> Terrain.PLAIN;
        };
    }

    @Test
    void phaseOwnershipFreezesAllFourArraysWithoutCopying() {
        var buffer = new ShoreBuffer(new ShorePlan(0, 0, 1, 1));
        assertThrows(IllegalStateException.class, buffer::publish);
        assertThrows(IllegalStateException.class, () -> buffer.weights(0, 1, 0, 0));
        buffer.distance(0, 3);
        buffer.beginWeights();
        assertThrows(IllegalStateException.class, buffer::beginWeights);
        assertThrows(IllegalStateException.class, () -> buffer.distance(0, 4));
        buffer.weights(0, .2f, .3f, .4f);
        var field = buffer.publish();
        assertThrows(IllegalStateException.class, buffer::publish);
        assertThrows(IllegalStateException.class, () -> buffer.distance(0, 5));
        assertThrows(IllegalStateException.class, () -> buffer.weights(0, 0, 0, 0));
        assertEquals(3f, field.distance(0, 0));
        assertEquals(.2f, field.hill(0, 0));
        assertEquals(.3f, field.stone(0, 0));
        assertEquals(.4f, field.wood(0, 0));
    }

    private static void compare(ShoreBaseField reference, ShoreBaseField actual) {
        var plan = actual.plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                same(reference, x, y, actual, x, y);
            }
        }
    }

    private static void same(ShoreBaseField a, int x, int y, ShoreBaseField b, int u, int v) {
        bits(a.distance(x, y), b.distance(u, v));
        bits(a.hill(x, y), b.hill(u, v));
        bits(a.stone(x, y), b.stone(u, v));
        bits(a.wood(x, y), b.wood(u, v));
    }

    private static void bits(float expected, float actual) {
        assertEquals(Float.floatToRawIntBits(expected), Float.floatToRawIntBits(actual));
    }
}
