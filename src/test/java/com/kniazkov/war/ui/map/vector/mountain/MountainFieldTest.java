package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainFieldTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void actualNeighboringBlockPlansAgreeAtAllScalesAndReverseOrder() {
        var geometry = geometry(64);
        var field = new MountainField(new MountainTerrain(geometry, List.of()));
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, (pen, map, area, figures) -> { }, RasterPadding.DEFAULT);
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var left = MountainFieldPlan.forArea(renderer.plan(0, 0, scale).area());
            var right = MountainFieldPlan.forArea(renderer.plan(1, 0, scale).area());
            var first = field.sample(left);
            var second = field.sample(right);
            compare(first, second, field.maxHeight());
            compare(second, field.sample(right), field.maxHeight());
            compare(first, field.sample(left), field.maxHeight());
        }
    }

    private static void compare(MountainSurface a, MountainSurface b, double max) {
        var left = a.plan();
        var right = b.plan();
        for (int y = Math.max(left.top(), right.top()); y < Math.min(left.bottom(), right.bottom()); y++) {
            for (int x = Math.max(left.left(), right.left()); x < Math.min(left.right(), right.right()); x++) {
                float z = a.height(x, y);
                assertEquals(z, b.height(x, y));
                assertTrue(z >= 0 && z <= max);
            }
        }
    }

    @Test
    void highForegroundConeFromNeighborActuallyExtendsBeyondOwnerAndWorldEdge() {
        var geometry = geometry(64);
        var field = new MountainField(new MountainTerrain(geometry, List.of()));
        var patch = field.sample(new MountainFieldPlan(540, -4, 650, 144));
        float leftOfOwner = 0;
        float rightOfOwner = 0;
        for (int y = 36; y < 144; y++) {
            for (int x = 540; x < 576; x++) {
                leftOfOwner = Math.max(leftOfOwner, patch.height(x, y));
            }
            for (int x = 576; x < 650; x++) {
                rightOfOwner = Math.max(rightOfOwner, patch.height(x, y));
            }
        }
        assertTrue(leftOfOwner > 2, "Скала должна выступать из соседнего блока");
        assertTrue(rightOfOwner > 30, "Высокий пик");
        var edge = field.sample(new MountainFieldPlan(-8, -8, 90, 90));
        assertEquals(0, edge.height(-4, -4));
        assertTrue(edge.height(18, 18) > 0);
        compare(edge, field.sample(new MountainFieldPlan(-4, -4, 45, 60)), field.maxHeight());
    }

    @Test
    void globalNoiseIsPeriodicAndWarpHasIndependentFiniteHalo() {
        var noise = MountainNoise.world();
        var rough = new MountainRoughness(noise, new MountainDomain(256, 256));
        for (int y = -600; y < 600; y += 7) {
            for (int x = -600; x < 600; x += 11) {
                double i = x + 0.125;
                double j = y + 0.25;
                assertEquals(noise.value(i, j), noise.value(i + 256, j - 256));
                assertTrue(Math.abs(noise.value(i, j)) <= 1);
                assertTrue(Math.abs(rough.warpX(i, j) - i) <= 6.3);
                assertTrue(Math.abs(rough.warpY(i, j) - j) <= 4.88);
            }
        }
        assertEquals(256L * 256 * Float.BYTES, noise.payloadBytes());
    }

    @Test
    void worstLegalPlanPayloadAndFrozenOwnershipAreBounded() {
        var field = new MountainField(new MountainTerrain(geometry(64), List.of()));
        int side = MountainFieldPlan.MAX_SIDE;
        var plan = new MountainFieldPlan(0, 0, side, side);
        assertEquals(4L * side * side, plan.resultBytes());
        assertEquals(4L * (side + 16) * (side + 12), plan.baseBytes());
        assertTrue(field.scratchBytes(plan) < RasterCache.DEFAULT_BUDGET / 4);
        assertThrows(IllegalArgumentException.class, () -> new MountainFieldPlan(0, 0, side + 1, side));
        assertThrows(ArithmeticException.class, () -> new MountainFieldPlan(Integer.MIN_VALUE, 0,
                Integer.MIN_VALUE + 1, 1));
        var buffer = new MountainSurface.Buffer(new MountainFieldPlan(0, 0, 2, 2));
        buffer.write(0, 0, 1);
        var result = buffer.publish();
        assertEquals(1, result.height(0, 0));
        assertThrows(IllegalStateException.class, () -> buffer.write(0, 0, 2));
        assertThrows(IllegalStateException.class, buffer::publish);
        assertThrows(IndexOutOfBoundsException.class, () -> result.height(2, 2));
        assertEquals(1, result.height(0, 0));
    }

    @Test
    void denseLargeWorldFitsLegalBlockAndFutureProjectionHalo() {
        var builder = new WorldMapBuilder(256);
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                builder.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        var geometry = new LandscapeGeometry(builder.build());
        var terrain = new MountainTerrain(geometry, List.of());
        var field = new MountainField(terrain);
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, (pen, map, area, figures) -> { },
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : SCALES) {
            for (double y : SCALES) {
                var raster = renderer.plan(7, 9, new RasterScale(x, y));
                var source = MountainFieldPlan.forArea(raster.area());
                var expanded = new MountainFieldPlan(source.left() - 14, source.top() - 14,
                        source.right() + 14, source.bottom() + 14 + (int) Math.ceil(MountainField.MAX_HEIGHT) + 4);
                assertTrue(expanded.width() <= MountainFieldPlan.MAX_SIDE);
                assertTrue(expanded.height() <= MountainFieldPlan.MAX_SIDE);
                assertEquals(expanded.baseBytes() + expanded.resultBytes()
                        + 8L * ((terrain.cones().size() + 63L) / 64), field.scratchBytes(expanded));
                assertTrue(raster.pixelBytes() + field.scratchBytes(expanded) < RasterCache.DEFAULT_BUDGET);
            }
        }
        assertTrue(field.maxHeight() <= MountainField.MAX_HEIGHT);
    }

    @Test
    void emptyWorldAndCancellationDoNotPublishPartialResults() {
        var flat = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var field = new MountainField(new MountainTerrain(flat, List.of()));
        assertEquals(0, field.maxHeight());
        var plan = new MountainFieldPlan(-10, -10, 50, 50);
        assertEquals(0, field.sample(plan).height(2, 2));
        var hills = new MountainField(new MountainTerrain(geometry(64), List.of()));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> hills.sample(plan));
        } finally {
            Thread.interrupted();
        }
        assertTrue(hills.sample(plan).height(18, 18) > 0);
    }

    private static LandscapeGeometry geometry(int size) {
        return new LandscapeGeometry(new WorldMapBuilder(size).terrain(new Cell(0, 0), Terrain.MOUNTAINS)
                .terrain(new Cell(16, 1), Terrain.MOUNTAINS).terrain(new Cell(16, 2), Terrain.MOUNTAINS)
                .terrain(new Cell(17, 2), Terrain.MOUNTAINS).terrain(new Cell(16, 3), Terrain.MOUNTAINS).build());
    }
}
