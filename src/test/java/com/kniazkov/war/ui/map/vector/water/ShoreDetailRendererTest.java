package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настоящий региональный рендерер на отрицательных краях и независимых блоках. */
class ShoreDetailRendererTest {
    private static final int CELL = RasterScale.CELL_PIXELS;
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void exactWholeAndIndependentBlocksBothOrdersAtEveryScale() {
        var source = source();
        var renderer = new ShoreDetailRenderer(new Shoreline(source, 84615));
        for (double scale : SCALES) {
            int size = (int) Math.round(640 * scale);
            var whole = draw(renderer, 0, 0, size * 2, size * 2, scale);
            var first = assemble(renderer, size, scale, false);
            var reverse = assemble(renderer, size, scale, true);
            assertEqual(whole, first, scale);
            assertEqual(first, reverse, scale);
        }
    }

    @Test
    void fieldBankOwnerAndNominalRiverAreIndependentFromSign() {
        var line = new Shoreline(source(), 84615);
        var field = new ShoreDetailField(new ShorePlan(-5, -5, 120, 280), line);
        assertTrue(field.validOwner(0, 0));
        assertFalse(field.validOwner(-1, 0));
        assertTrue(field.river(36.2, 40.8));
        assertFalse(field.riverFree(new ShorePlan(32, 35, 37, 39)));
        assertTrue(field.riverFree(new ShorePlan(0, 0, 36, 36)));
        assertEquals(line.materials(field.shore().plan()).value(ShoreMaterial.BANK, 36, 40), field.bank(36, 40));
    }

    @Test
    void interruptionMidStripCannotPublishPartialRasterAndRestoresReservation() {
        var map = new WorldMapBuilder(64).terrain(new Cell(1, 1), Terrain.WATER).build();
        var scene = new VectorScene(new LandscapeGeometry(map), List.of());
        var artist = new ShoreDetailRenderer(new Shoreline(source(), 84615));
        var calls = new AtomicInteger();
        var renderer = new BlockRasterizer(scene, (pen, geometry, area, figures) -> {
            pen.scale(1.0 / CELL, 1.0 / CELL);
            artist.draw(pen, new ShoreDetailPlan(ShorePlan.forArea(area)), (field, side, canvas) ->
                    canvas.compound(Color.WHITE, .7f, path -> {
                        path.moveTo(0, 0);
                        path.lineTo(500, 500);
                        path.lineTo(250, 500);
                        path.close();
                        if (calls.incrementAndGet() == 2) {
                            Thread.currentThread().interrupt();
                        }
                    }));
        }, RasterPadding.DEFAULT);
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(scene, "shore-detail", scale, 0, 0);
        var cache = new RasterCache(64L * 1024 * 1024);
        var token = cache.reserve(key, renderer.plan(0, 0, scale)).orElseThrow();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
            assertTrue(cache.find(key).isEmpty());
            assertEquals(2, calls.get());
        } finally {
            Thread.interrupted();
            cache.abort(token);
        }
        assertEquals(0, cache.reservedBytes());
    }

    private static ShoreSource source() {
        return new ShoreSource(64, 64, (x, y) -> {
            if (x == 1 && y == 1) {
                return Terrain.RIVER;
            }
            if (x == 2 && (y == 3 || y == 6)) {
                return Terrain.FOREST;
            }
            return (x + y / 4) % 7 < 3 ? Terrain.WATER : Terrain.HILLS;
        });
    }

    private static BufferedImage assemble(ShoreDetailRenderer renderer, int size, double scale, boolean reverse) {
        var result = new BufferedImage(size * 2, size * 2, BufferedImage.TYPE_INT_ARGB_PRE);
        for (int i = 0; i < 4; i++) {
            int index = reverse ? 3 - i : i;
            int x = index % 2 * size;
            int y = index / 2 * size;
            var block = draw(renderer, x, y, size, size, scale);
            result.getRaster().setRect(x, y, block.getRaster());
        }
        return result;
    }

    private static BufferedImage draw(ShoreDetailRenderer renderer, int x, int y, int width, int height,
                                      double scale) {
        // Полная фигура и AA за физическим краем исключают подмену окрестности
        // при сравнении независимых блоков. Дробный перенос общий для всех.
        int pad = 12;
        var image = new BufferedImage(width + 2 * pad, height + 2 * pad, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(0x456872));
            pen.fillRect(0, 0, image.getWidth(), image.getHeight());
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double tx = pad - x + .375;
            double ty = pad - y + .625;
            pen.setTransform(new AffineTransform(scale, 0, 0, scale, tx, ty));
            var visible = new ShorePlan((int) Math.floor(-tx / scale), (int) Math.floor(-ty / scale),
                    (int) Math.ceil((image.getWidth() - tx) / scale) + 1,
                    (int) Math.ceil((image.getHeight() - ty) / scale) + 1);
            renderer.draw(pen, new ShoreDetailPlan(visible), ShoreDetailRendererTest::paint);
        } finally {
            pen.dispose();
        }
        return image.getSubimage(pad, pad, width, height);
    }

    private static void paint(ShoreDetailField field, ShoreField.Side side, ShoreDetailRenderer.Canvas canvas) {
        canvas.compound(side == ShoreField.Side.WATER ? new Color(0xf4fffb) : new Color(0x382c21),
                .6f, path -> {
                    var owners = field.owners();
                    for (int y = owners.top(); y < owners.bottom(); y++) {
                        WaterTopology.checkpoint();
                        for (int x = owners.left(); x < owners.right(); x++) {
                            if (Math.floorMod(x + 3 * y, 41) == 0 && field.validOwner(x, y)) {
                                mark(path, x, y);
                            }
                        }
                    }
                });
    }

    private static void mark(ShoreDetailPath path, int x, int y) {
        path.moveTo(x - 2.4, y - .3);
        path.quadTo(x + 2.7, y - 1.5, x + 6.1, y + .8);
        path.lineTo(x + 1.5, y + 2.3);
        path.close();
    }

    private static void assertEqual(BufferedImage a, BufferedImage b, double scale) {
        int changed = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    changed++;
                }
            }
        }
        assertEquals(0, changed, "Масштаб " + scale);
    }
}
