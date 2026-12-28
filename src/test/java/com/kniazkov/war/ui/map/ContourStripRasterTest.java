package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.StripContours;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Полосы внутри настоящего блока и четыре независимо запрошенных блока. */
class ContourStripRasterTest {
    @Test
    void worldEdgeFourBlocksWholeAndBothOrdersAtEveryScale() {
        var prepared = prepare(false);
        var whole = prepare(true);
        for (double ratio : ForestRasterTest.SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var reference = MeadowRasterFixture.onePass(whole, 0, 0, scale);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(reference, first, split, split);
            assertEquals(0, difference.changed(), () -> scale + ": " + difference);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, split, split).changed());
        }
    }

    @Test
    void cancelledStripInsideActualBlockCannotBePublished() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, (pen, world, area, figures) -> {
            pen.scale(1. / RasterScale.CELL_PIXELS, 1. / RasterScale.CELL_PIXELS);
            var field = ShorePlan.forArea(area);
            var region = new ContourRegion(field.left(), field.top(), field.width(), field.height());
            var reads = new AtomicInteger();
            var grid = new ContourGrid(region, (x, y) -> {
                if (reads.incrementAndGet() == 100) {
                    Thread.currentThread().interrupt();
                }
                return 1;
            }, 1, .5, 0);
            StripContours.draw(pen, grid);
        }, RasterPadding.DEFAULT);
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(scene, "contour", scale, 0, 0);
        var plan = renderer.plan(0, 0, scale);
        var cache = new RasterCache(plan.pixelBytes());
        var token = cache.reserve(key, plan).orElseThrow();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
            assertTrue(cache.find(key).isEmpty());
        } finally {
            Thread.interrupted();
            cache.abort(token);
        }
        assertEquals(0, cache.reservedBytes());
    }

    private static PreparedRaster prepare(boolean whole) {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var scene = new VectorScene(geometry, List.of());
        return new PreparedRaster(scene, (g, world, area, figures) -> paint(g, area, whole),
                RasterPadding.DEFAULT);
    }

    private static void paint(Graphics2D pen, WorldBounds area, boolean whole) {
        pen.setColor(new Color(0x526b89));
        pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                area.bottom() - area.top()));
        pen.setColor(new Color(0x769958));
        pen.fill(new Rectangle2D.Double(9, 0, 14, 32));
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1. / RasterScale.CELL_PIXELS, 1. / RasterScale.CELL_PIXELS);
            var field = ShorePlan.forArea(area);
            var region = new ContourRegion(field.left(), field.top(), field.width(), field.height());
            coat(local, region, whole, .2, new Color(0x217dc8));
            coat(local, region, whole, .8, new Color(0x0f5290));
        } finally {
            local.dispose();
        }
    }

    private static void coat(Graphics2D pen, ContourRegion region, boolean whole, double level, Color color) {
        var grid = new ContourGrid(region, (x, y) -> Math.sin(x * .009) + Math.cos(y * .011)
                + .25 * Math.sin((x + y) * .019), 1, level, -3);
        pen.setColor(color);
        pen.setComposite(AlphaComposite.SrcOver.derive(.47f));
        if (whole) {
            pen.fill(Contour.trace(grid).path());
        } else {
            StripContours.draw(pen, grid);
        }
    }
}
