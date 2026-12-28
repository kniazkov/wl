package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.forest.ForestPlanting;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальный изолированный лес, не подключённый пока к игровому экрану. */
class ForestRasterTest {
    static final List<Double> SCALES = List.of(.25, .5, .75, 1., 1.2349, 1.25, 1.5, 1.75, 2.);

    @Test
    void exactWholeAndFourBlocksBothOrdersAtAllScalesWithWorldEdge() {
        var prepared = prepare(map());
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(first, full, split, split);
            assertEquals(0, difference.changed(), () -> ratio + ": " + difference);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, split, split).changed());
        }
    }

    @Test
    void budgetEvictionAndCancellationRetainExactPixels() {
        var prepared = prepare(map());
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(prepared.scene(), "forest", scale, 0, 0);
        var other = new RasterKey(prepared.scene(), "forest", scale, 1, 0);
        var plan = renderer.plan(0, 0, scale);
        assertEquals(RasterScratch.bytes(plan.padded()) + 728, plan.scratchBytes());
        assertEquals(RasterScratch.bytes(plan.interior()) + 2 * RasterScratch.bytes(plan.padded()) + 728,
                plan.pixelBytes());
        var tooSmall = new RasterCache(plan.pixelBytes() - 1);
        assertTrue(tooSmall.reserve(key, plan).isEmpty());
        var cache = new RasterCache(plan.pixelBytes());
        int[] first = render(cache, renderer, key);
        render(cache, renderer, other);
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(first, render(cache, renderer, key));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }

    static PreparedRaster prepare(WorldMap map) {
        var geometry = new LandscapeGeometry(map);
        var figures = ForestPlanting.figures(geometry, RoadSegment.on(map));
        return new PreparedRaster(new VectorScene(geometry, figures), new Painter(), RasterPadding.DEFAULT);
    }

    private static int[] render(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var token = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        return MeadowRasterFixture.pixels(block.image());
    }

    static WorldMap map() {
        var map = new WorldMapBuilder(64);
        for (int y = 13; y <= 19; y++) {
            for (int x = 13; x <= 19; x++) {
                if (x != 18 || y != 14) {
                    map.terrain(new Cell(x, y), Terrain.FOREST);
                }
            }
        }
        for (int x = 12; x <= 20; x++) {
            map.road(new Cell(x, 16));
        }
        return map.terrain(new Cell(0, 0), Terrain.FOREST).terrain(new Cell(4, 6), Terrain.FOREST)
                .terrain(new Cell(12, 14), Terrain.HILLS).terrain(new Cell(11, 13), Terrain.MOUNTAINS)
                .terrain(new Cell(16, 15), Terrain.MOUNTAINS).terrain(new Cell(16, 17), Terrain.MOUNTAINS)
                .terrain(new Cell(20, 16), Terrain.RIVER).bridge(new Cell(20, 16)).build();
    }

    private static final class Painter implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(0x70a649));
            pen.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
            ForestPainter.draw(pen, area, figures);
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return ForestPainter.scratchBytes(padded);
        }
    }
}
