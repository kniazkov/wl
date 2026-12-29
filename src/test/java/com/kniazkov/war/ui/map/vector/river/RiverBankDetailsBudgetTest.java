package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Фазовый резерв вместе с общим индексом и внешними растровыми буферами. */
final class RiverBankDetailsBudgetTest {
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void all729ActualPlansFitBoundIncludingWorstSharedIndex() {
        for (int size : new int[]{64, 128, 256}) {
            for (int mode = 0; mode < 3; mode++) {
                var geography = RiverMemoryTest.geography(size, mode);
                var field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geography)));
                assertTrue(field.preparationBytes() < RasterCache.DEFAULT_BUDGET);
                var r = new BlockRasterizer(new VectorScene(geography, List.of()),
                        new Probe(new RiverBankDetails(field)),
                        new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
                for (double x : SCALES) {
                    for (double y : SCALES) {
                        long bytes = r.plan(size / 32, size / 32, new RasterScale(x, y)).pixelBytes();
                        assertTrue(field.bytes() + bytes <= RasterCache.DEFAULT_BUDGET);
                    }
                }
            }
        }
    }

    @Test
    void actualBankPixelsExactAfterEvictionAndReopen() {
        var map = RiverCases.mixed().build();
        var geometry = new LandscapeGeometry(map);
        var scene = new VectorScene(geometry, List.of());
        var field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geometry)));
        var r = new BlockRasterizer(scene, new Probe(new RiverBankDetails(field)), RasterPadding.DEFAULT);
        var scale = new RasterScale(.25, .25);
        var first = new RasterKey(scene, "river-banks", scale, 0, 0);
        var second = new RasterKey(scene, "river-banks", scale, 1, 0);
        var cache = new RasterCache(Math.max(r.plan(0, 0, scale).pixelBytes(), r.plan(1, 0, scale).pixelBytes()));
        int[] expected = render(cache, r, first, 0);
        render(cache, r, second, 1);
        assertTrue(cache.find(first).isEmpty());
        assertArrayEquals(expected, render(cache, r, first, 0));
        var reopened = new BlockRasterizer(scene, new Probe(new RiverBankDetails(new RiverLandscapeField(
                new RiverGeometry(new RiverTopology(new LandscapeGeometry(map)))))), RasterPadding.DEFAULT);
        var raster = reopened.rasterize(0, 0, scale).image();
        assertArrayEquals(expected, raster.getRGB(0, 0, raster.getWidth(), raster.getHeight(), null, 0,
                raster.getWidth()));
        assertEquals(0, cache.reservedBytes());
    }

    private static int[] render(RasterCache cache, BlockRasterizer r, RasterKey key, int block) {
        var token = cache.reserve(key, r.plan(block, 0, key.scale())).orElseThrow();
        assertTrue(cache.complete(token, r.rasterize(block, 0, key.scale())));
        var image = cache.find(key).orElseThrow().image();
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private record Probe(RiverBankDetails renderer) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(0x70a649));
            pen.fill(new java.awt.geom.Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            renderer.draw(pen, renderer.plan(area));
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return renderer.plan(area).scratchBytes(new RasterScale(
                    Math.clamp(padded.width() / ((area.right() - area.left()) * RasterScale.CELL_PIXELS), .25, 2),
                    Math.clamp(padded.height() / ((area.bottom() - area.top()) * RasterScale.CELL_PIXELS), .25, 2)));
        }
    }
}
