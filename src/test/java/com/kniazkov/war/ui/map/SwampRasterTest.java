package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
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
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.swamp.SwampLandscape;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные границы блоков проходят через болото и его настоящий берег. */
final class SwampRasterTest {
    @Test
    void actualWholeFourAndReverseMatchAllNineScales() {
        var prepared = prepare();
        for (double ratio : new double[]{.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2}) {
            var scale = new RasterScale(ratio, ratio);
            var whole = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var four = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(whole, four, split, split);
            assertEquals(0, difference.changed(), () -> ratio + ": " + difference);
            assertEquals(0, MeadowRasterFixture.compare(four, reverse, split, split).changed());
            var crop = new Rectangle(scale.edgeX(13) + 3, scale.edgeY(14) + 1,
                    scale.edgeX(7) - 7, scale.edgeY(6) - 5);
            assertEquals(0, MeadowRasterFixture.compare(whole.getSubimage(crop.x, crop.y, crop.width, crop.height),
                    cropped(prepared, scale, crop), split - crop.x, split - crop.y).changed());
        }
    }

    private static BufferedImage cropped(PreparedRaster prepared, RasterScale scale, Rectangle crop) {
        int mx = (int) Math.ceil(prepared.padding().cells() * scale.cellWidth()) + prepared.padding().pixels();
        int my = (int) Math.ceil(prepared.padding().cells() * scale.cellHeight()) + prepared.padding().pixels();
        int left = crop.x - mx;
        int top = crop.y - my;
        var image = new BufferedImage(crop.width + 2 * mx, crop.height + 2 * my, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            pen.translate(-left, -top);
            pen.scale(scale.cellWidth(), scale.cellHeight());
            var area = new WorldBounds(left / scale.cellWidth(), top / scale.cellHeight(),
                    (left + image.getWidth()) / scale.cellWidth(), (top + image.getHeight()) / scale.cellHeight());
            prepared.painter().draw(pen, prepared.scene().geometry(), area, prepared.scene().query(area));
        } finally {
            pen.dispose();
        }
        return image.getSubimage(mx, my, crop.width, crop.height);
    }

    @Test
    void actualEvictionRecreationAndCancellationKeepExactPixels() {
        var p = prepare();
        var renderer = new BlockRasterizer(p.scene(), p.painter(), p.padding());
        var scale = new RasterScale(.25, .25);
        var first = new RasterKey(p.scene(), "swamp", scale, 0, 0);
        var other = new RasterKey(p.scene(), "swamp", scale, 1, 0);
        var a = renderer.plan(0, 0, scale);
        var b = renderer.plan(1, 0, scale);
        var cache = new RasterCache(Math.max(a.pixelBytes(), b.pixelBytes()));
        var expected = render(renderer, cache, first);
        render(renderer, cache, other);
        assertTrue(cache.find(first).isEmpty());
        assertArrayEquals(expected, render(renderer, cache, first));
        var restored = prepare();
        var reopened = new BlockRasterizer(restored.scene(), restored.painter(), restored.padding());
        assertArrayEquals(expected, MeadowRasterFixture.pixels(reopened.rasterize(0, 0, scale).image()));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }

    private static int[] render(BlockRasterizer renderer, RasterCache cache, RasterKey key) {
        var reservation = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        assertTrue(cache.complete(reservation, renderer.rasterize(key.column(), key.row(), key.scale())));
        return MeadowRasterFixture.pixels(cache.find(key).orElseThrow().image());
    }

    private static PreparedRaster prepare() {
        var b = new WorldMapBuilder(64);
        b.terrain(new Cell(3, 3), Terrain.SWAMP);
        for (int y = 13; y < 20; y++) {
            for (int x = 12; x < 19; x++) {
                if ((x + y) % 4 != 0) {
                    b.terrain(new Cell(x, y), Terrain.SWAMP);
                }
            }
            b.terrain(new Cell(19, y), Terrain.RIVER);
        }
        for (int y = 20; y < 23; y++) {
            for (int x = 15; x < 25; x++) {
                b.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var geometry = new LandscapeGeometry(b.build());
        var swamp = new SwampLandscape(geometry, new RiverLandscape(geometry));
        return new PreparedRaster(new VectorScene(geometry, List.of()), new SwampRasterProbe(swamp),
                RasterPadding.DEFAULT);
    }
}
