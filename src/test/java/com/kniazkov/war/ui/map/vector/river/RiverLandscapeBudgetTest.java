package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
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
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Комбинация всех фаз и общих индексов не превышает бюджет двух внешних растров. */
final class RiverLandscapeBudgetTest {
    @Test
    void all729PlansFitCombinedBound() {
        for (int size : new int[]{64, 128, 256}) {
            for (int mode = 0; mode < 3; mode++) {
                var geo = geography(size, mode);
                var facade = new RiverLandscape(geo);
                assertTrue(facade.preparationBytes() <= RasterCache.DEFAULT_BUDGET);
                var rasterizer = new BlockRasterizer(new VectorScene(geo, List.of()), new Probe(facade),
                        new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
                for (double x : RiverLandscapeRaster.SCALES) {
                    for (double y : RiverLandscapeRaster.SCALES) {
                        long bytes = rasterizer.plan(size / 32, size / 32, new RasterScale(x, y)).pixelBytes();
                        assertTrue(facade.bytes() + bytes <= RasterCache.DEFAULT_BUDGET,
                                "Резерв " + size + " " + mode + " " + x + " " + y);
                    }
                }
            }
        }
    }

    static LandscapeGeometry geography(int size, int mode) {
        var b = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                b.terrain(new Cell(x, y), terrain(mode, x, y));
            }
        }
        return new LandscapeGeometry(b.build());
    }

    private static Terrain terrain(int mode, int x, int y) {
        return switch (mode) {
            case 0 -> Terrain.RIVER;
            case 1 -> (x + y) % 2 == 0 ? Terrain.RIVER : Terrain.WATER;
            case 2 -> y % 2 == 0 || x % 4 == 0 ? Terrain.RIVER : x % 4 == 1 ? Terrain.WATER : Terrain.PLAIN;
            default -> throw new IllegalArgumentException("Неизвестная карта нагрузки");
        };
    }

    @Test
    void actualCombinedBlocksExactAfterCacheEvictionAndReopen() {
        var map = RiverCases.mixed().build();
        var geo = new LandscapeGeometry(map);
        var scene = new VectorScene(geo, List.of());
        var r = new BlockRasterizer(scene, new Probe(new RiverLandscape(geo)), RasterPadding.DEFAULT);
        var scale = new RasterScale(.25, .25);
        var first = new RasterKey(scene, "river-landscape", scale, 0, 0);
        var second = new RasterKey(scene, "river-landscape", scale, 1, 0);
        var cache = new RasterCache(Math.max(r.plan(0, 0, scale).pixelBytes(), r.plan(1, 0, scale).pixelBytes()));
        int[] expected = render(cache, r, first, 0);
        render(cache, r, second, 1);
        assertTrue(cache.find(first).isEmpty());
        assertArrayEquals(expected, render(cache, r, first, 0));
        var reopened = new BlockRasterizer(scene, new Probe(new RiverLandscape(new LandscapeGeometry(map))),
                RasterPadding.DEFAULT);
        assertArrayEquals(expected, RiverLandscapeRaster.pixels(reopened.rasterize(0, 0, scale).image()));
        assertEquals(0, cache.reservedBytes());
    }

    private static int[] render(RasterCache cache, BlockRasterizer r, RasterKey key, int block) {
        var token = cache.reserve(key, r.plan(block, 0, key.scale())).orElseThrow();
        assertTrue(cache.complete(token, r.rasterize(block, 0, key.scale())));
        return RiverLandscapeRaster.pixels(cache.find(key).orElseThrow().image());
    }

    record Probe(RiverLandscape facade) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geography, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(RiverLandscapeRaster.GROUND));
            pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            facade.draw(pen, area);
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return facade.scratchBytes(padded, area);
        }
    }
}
