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
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainProjectionTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void realNeighboringBlockPlansMatchOnePassAndReverseAtAllScales() {
        var geometry = geometry();
        var projector = new MountainProjector(new MountainField(new MountainTerrain(geometry, List.of())));
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, (pen, map, area, figures) -> { }, RasterPadding.DEFAULT);
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var left = projector.plan(renderer.plan(0, 0, scale).area());
            var right = projector.plan(renderer.plan(1, 0, scale).area());
            var first = projector.project(left);
            var second = projector.project(right);
            compare(first, second);
            var union = new MountainProjectionPlan(left.left(), Math.min(left.top(), right.top()),
                    right.right(), Math.max(left.bottom(), right.bottom()), left.margin());
            var full = projector.project(union);
            compare(first, full);
            compare(second, full);
            compare(second, projector.project(right));
            compare(first, projector.project(left));
        }
    }

    private static void compare(MountainProjection first, MountainProjection second) {
        var a = first.plan();
        var b = second.plan();
        for (int y = Math.max(a.top(), b.top()); y < Math.min(a.bottom(), b.bottom()); y++) {
            for (int x = Math.max(a.left(), b.left()); x < Math.min(a.right(), b.right()); x++) {
                assertEquals(first.sourceY(x, y), second.sourceY(x, y));
                assertEquals(first.depth(x, y), second.depth(x, y));
                assertEquals(first.tone(x, y), second.tone(x, y));
                assertEquals(first.boosted(x, y), second.boosted(x, y));
                assertEquals(first.depth(x, y), first.sourceY(x, y) - y, 1e-11);
            }
        }
    }

    @Test
    void highPeakOutsideRequestedSourceOwnerAndBothVerticalGapBorders() {
        // Искусственно высокий пик начинается южнее области и правее шва блока.
        // Соседний запрос обязан увидеть передний склон и ту же светлую грань.
        var cones = List.of(new MountainCone(584, 600, 68.6, 37.3, 0.4));
        var field = new MountainField(new MountainDomain(64, 64), cones, new MountainIndex(64, cones),
                MountainNoise.world());
        var projector = new MountainProjector(field);
        int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
        var whole = projector.project(new MountainProjectionPlan(530, 500, 640, 650, margin));
        var near = projector.project(new MountainProjectionPlan(530, 500, 576, 576, margin));
        compare(whole, near);
        assertTrue(maxDepth(near) > 35, "В пределах другого блока должен быть высокий склон");
        for (int y = 510; y < 630; y += 7) {
            var stripe = projector.project(new MountainProjectionPlan(542, y, 616, y + 1, margin));
            compare(whole, stripe);
        }
    }

    private static double maxDepth(MountainProjection projection) {
        var plan = projection.plan();
        double max = 0;
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                max = Math.max(max, projection.depth(x, y));
            }
        }
        return max;
    }

    @Test
    void actualWorldEdgesAndImmutableGapBuffer() {
        var projector = new MountainProjector(new MountainField(new MountainTerrain(geometry(), List.of())));
        int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
        var edge = projector.project(new MountainProjectionPlan(-20, -20, 90, 90, margin));
        compare(edge, projector.project(new MountainProjectionPlan(-4, -4, 47, 36, margin)));
        assertEquals(0, edge.depth(-4, -4));
        assertEquals(-4, edge.sourceY(-4, -4));
        assertEquals(0, edge.tone(-4, -4));
        var plan = new MountainProjectionPlan(0, 0, 2, 2, margin);
        var buffer = new MountainProjectionBuffer(plan);
        buffer.write(0, 0, 3, 3, 0.6);
        buffer.boost(0, 0);
        var result = buffer.publish();
        assertEquals(3, result.sourceY(0, 0));
        assertEquals(3, result.depth(0, 0));
        assertEquals(0.6f, result.tone(0, 0));
        assertTrue(result.boosted(0, 0));
        assertThrows(IllegalStateException.class, () -> buffer.write(0, 0, 4, 4, 1));
        assertThrows(IllegalStateException.class, () -> buffer.boost(1, 1));
        assertThrows(IllegalStateException.class, buffer::publish);
    }

    @Test
    void maxPlanIncludesSourceAndBothRasterPhasesWithoutHiddenBuffers() {
        var mountains = new WorldMapBuilder(256);
        var hills = new WorldMapBuilder(256);
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                mountains.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                hills.terrain(new Cell(x, y), Terrain.HILLS);
            }
        }
        var geometry = new LandscapeGeometry(mountains.build());
        var field = new MountainField(new MountainTerrain(geometry, List.of()));
        var projector = new MountainProjector(field);
        var hillProjector = new HillProjector(new HillField(new LandscapeGeometry(hills.build())));
        var renderer = new BlockRasterizer(new VectorScene(geometry, List.of()), (g, m, a, f) -> { },
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : SCALES) {
            for (double y : SCALES) {
                budget(renderer, projector, hillProjector, field, new RasterScale(x, y));
            }
        }
        int side = MountainProjectionPlan.MAX_SIDE;
        var max = new MountainProjectionPlan(0, 0, side, side, (int) Math.ceil(MountainField.MAX_HEIGHT) + 1);
        assertEquals(MountainFieldPlan.MAX_SIDE, max.sourcePlan().height());
        assertEquals(20L * side * side + 8L * (((long) side * side + 63) / 64), max.resultBytes());
        assertThrows(IllegalArgumentException.class, () -> new MountainProjectionPlan(0, 0, side + 1, side, 1));
    }

    private static void budget(BlockRasterizer renderer, MountainProjector projector, HillProjector hills,
                               MountainField field, RasterScale scale) {
        var raster = renderer.plan(7, 9, scale);
        var plan = projector.plan(raster.area());
        var contact = new MountainProjectionPlan(plan.left() - 14, plan.top() - 14, plan.right() + 14,
                plan.bottom() + 14, plan.margin());
        assertEquals(field.scratchBytes(contact.sourcePlan()) + contact.resultBytes(), projector.scratchBytes(contact));
        var hill = hills.plan(raster.area());
        long hillWorking = hill.pixelBytes() + HillContours.scratchBytes(hill);
        var scree = new MountainScreePlan(plan);
        var mask = scree.contacts().maskPlan();
        long mountainWorking = Math.max(projector.scratchBytes(mask),
                Math.max(MountainMasker.scratchBytes(mask), scree.scratchBytes()));
        long peak = raster.pixelBytes() + MeadowGround.scratchBytes(raster.padded())
                + Math.max(hillWorking, mountainWorking);
        assertTrue(peak <= RasterCache.DEFAULT_BUDGET);
    }

    @Test
    void flatAndCancellationDoNotPublishPartialProjection() {
        var flat = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var projector = new MountainProjector(new MountainField(new MountainTerrain(flat, List.of())));
        var plan = projector.plan(new WorldBounds(1, 1, 2, 2));
        var result = projector.project(plan);
        assertEquals(0, result.depth(54, 54));
        assertEquals(54, result.sourceY(54, 54));
        assertTrue(!result.boosted(54, 54));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> projector.project(plan));
        } finally {
            Thread.interrupted();
        }
        assertThrows(IllegalArgumentException.class, () -> projector.project(new MountainProjectionPlan(
                plan.left(), plan.top(), plan.right(), plan.bottom(), plan.margin() + 1)));
    }

    private static LandscapeGeometry geometry() {
        return new LandscapeGeometry(new WorldMapBuilder(64).terrain(new Cell(0, 0), Terrain.MOUNTAINS)
                .terrain(new Cell(16, 1), Terrain.MOUNTAINS).terrain(new Cell(16, 2), Terrain.MOUNTAINS)
                .terrain(new Cell(17, 2), Terrain.MOUNTAINS).terrain(new Cell(16, 3), Terrain.MOUNTAINS).build());
    }
}
