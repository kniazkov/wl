package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Полная сцена, которую строит GamePanel, со всеми типами берегов, устьем и новым руслом. */
final class WaterSceneTest {
    @Test
    void actualCompositionRegionalSeamsBothOrdersAllNineScales() {
        var prepared = MountainSceneTest.prepare(map());
        for (double ratio : ForestRasterTest.SCALES) {
            var scale = new RasterScale(ratio, ratio);
            // Небольшая физическая вырезка вокруг настоящего стыка
            // блоков 16/16. Все художники, padding и преобразование
            // ровно те же; полные 16×16 блоки проверяются ниже и в
            // отдельных тестах каждой водной фазы.
            var whole = crop(prepared, scale, new Rectangle(14, 14, 4, 4));
            var first = assemble(prepared, scale, false);
            var reverse = assemble(prepared, scale, true);
            int split = scale.edgeX(16) - scale.edgeX(14);
            assertEquals(0, MeadowRasterFixture.compare(whole, first, split, split).changed(), () -> "" + ratio);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, split, split).changed(), () -> "" + ratio);
        }
    }

    @Test
    void actualOpenEdgeEvictionReopenAndCancellationPreservePixels() {
        var map = map();
        var prepared = MountainSceneTest.prepare(map);
        var renderer = MountainSceneTest.renderer(prepared);
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(prepared.scene(), "water", scale, 0, 0);
        var other = new RasterKey(prepared.scene(), "water", scale, 0, 1);
        var plan = renderer.plan(0, 0, scale);
        var otherPlan = renderer.plan(0, 1, scale);
        assertTrue(plan.pixelBytes() <= RasterCache.DEFAULT_BUDGET);
        var cache = new RasterCache(Math.max(plan.pixelBytes(), otherPlan.pixelBytes()));
        var first = render(cache, renderer, key);
        render(cache, renderer, other);
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(first, render(cache, renderer, key));
        var reopened = MountainSceneTest.prepare(map);
        assertArrayEquals(first, MeadowRasterFixture.pixels(MountainSceneTest.renderer(reopened)
                .rasterize(0, 0, scale).image()));
        assertEquals(0, cache.reservedBytes());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void waterAndRiverTilesDisappearButBridgeStillExact() {
        var map = map();
        var prepared = MountainSceneTest.prepare(map);
        var block = MountainSceneTest.renderer(prepared).rasterize(0, 0, new RasterScale(1, 1)).image();
        var old = new BufferedImage(576, 576, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = old.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            new ClassicBackground(map, RoadSegment.on(map)).draw(pen, new Rectangle(0, 0, 16, 16));
        } finally {
            pen.dispose();
        }
        int waterX = 2 * 36 + 18;
        int waterY = 15 * 36 + 18;
        assertNotEquals(old.getRGB(waterX, waterY), block.getRGB(waterX, waterY));
        assertEquals(255, block.getRGB(waterX, waterY) >>> 24);
        // Настоящее русло в трёх клетках от устья уже новое.
        int riverX = 8 * 36 + 18;
        int riverY = 11 * 36 + 18;
        assertNotEquals(old.getRGB(riverX, riverY), block.getRGB(riverX, riverY));
        assertEquals(255, block.getRGB(riverX, riverY) >>> 24);
        // Непрозрачный центр прежнего настила и дороги совпадает точно.
        // Не заменяем прежний настил макетом будущего моста.
        int river = 8 * 36 + 12;
        int row = 10 * 36 + 12;
        assertArrayEquals(old.getRGB(river, row, 12, 12, null, 0, 12),
                block.getRGB(river, row, 12, 12, null, 0, 12));
    }

    private static int[] render(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var token = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        return MeadowRasterFixture.pixels(block.image());
    }

    private static BufferedImage assemble(PreparedRaster prepared, RasterScale scale, boolean reverse) {
        int left = scale.edgeX(14);
        int top = scale.edgeY(14);
        var result = new BufferedImage(scale.edgeX(18) - left, scale.edgeY(18) - top,
                BufferedImage.TYPE_INT_ARGB_PRE);
        for (int i = 0; i < 4; i++) {
            int index = reverse ? 3 - i : i;
            int x = 14 + index % 2 * 2;
            int y = 14 + index / 2 * 2;
            var part = crop(prepared, scale, new Rectangle(x, y, 2, 2));
            result.getRaster().setRect(scale.edgeX(x) - left, scale.edgeY(y) - top, part.getRaster());
        }
        return result;
    }

    private static BufferedImage crop(PreparedRaster prepared, RasterScale scale, Rectangle cells) {
        int marginX = (int) Math.ceil(prepared.padding().cells() * scale.cellWidth()) + prepared.padding().pixels();
        int marginY = (int) Math.ceil(prepared.padding().cells() * scale.cellHeight()) + prepared.padding().pixels();
        int left = scale.edgeX(cells.x) - marginX;
        int top = scale.edgeY(cells.y) - marginY;
        int width = scale.edgeX(cells.x + cells.width) - left + marginX;
        int height = scale.edgeY(cells.y + cells.height) - top + marginY;
        var result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = result.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            pen.translate(-left, -top);
            pen.scale(scale.cellWidth(), scale.cellHeight());
            var area = new WorldBounds(left / scale.cellWidth(), top / scale.cellHeight(),
                    (left + width) / scale.cellWidth(), (top + height) / scale.cellHeight());
            prepared.painter().draw(pen, prepared.scene().geometry(), area, prepared.scene().query(area));
        } finally {
            pen.dispose();
        }
        return result.getSubimage(marginX, marginY, width - 2 * marginX, height - 2 * marginY);
    }

    static WorldMap map() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 35; y++) {
            for (int x = 0; x < 35; x++) {
                if (y >= 12 + x % 5 || x <= 3 && y <= 4) {
                    builder.terrain(new Cell(x, y), Terrain.WATER);
                }
            }
        }
        // Четыре сухих кромки, вогнутая бухта, остров, диагональное касание и узкий пролив.
        builder.terrain(new Cell(15, 15), Terrain.FOREST).terrain(new Cell(17, 14), Terrain.HILLS)
                .terrain(new Cell(18, 15), Terrain.MOUNTAINS).terrain(new Cell(14, 16), Terrain.PLAIN)
                .terrain(new Cell(15, 17), Terrain.PLAIN).terrain(new Cell(17, 18), Terrain.FOREST)
                .terrain(new Cell(18, 18), Terrain.PLAIN).terrain(new Cell(18, 19), Terrain.PLAIN);
        for (int y = 9; y <= 14; y++) {
            builder.terrain(new Cell(8, y), Terrain.RIVER);
        }
        builder.bridge(new Cell(8, 10)).road(new Cell(7, 10)).road(new Cell(9, 10));
        return builder.build();
    }
}
