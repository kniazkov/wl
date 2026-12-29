package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaterRenderPlan;
import com.kniazkov.war.ui.map.vector.water.WaterRenderer;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные поля и итоговые пиксели художника, а не схематический штрих. */
final class RiverRendererTest {
    private static final int GROUND = 0x70a649;
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void localRegionsAtRealBlockCrossingMatchWholeReverseAndCropAtNineScales() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var painter = new RiverRenderer(new RiverLandscapeField(RiverCases.geometry(builder.build())));
        for (double scale : SCALES) {
            compareCrossing(painter, scale);
        }
    }

    private static void compareCrossing(RiverRenderer painter, double scale) {
        // Физические границы рассчитываются один раз в глобальной сетке;
        // четыре самостоятельных региона пересекают настоящий стык 16/16.
        int at = (int) Math.round(16 * 36 * scale);
        int half = (int) Math.round(48 * scale);
        var bounds = new Rectangle(at - half, at - half, half * 2, half * 2);
        var whole = render(painter, bounds, scale);
        for (boolean reverse : new boolean[]{false, true}) {
            for (int i = 0; i < 4; i++) {
                int index = reverse ? 3 - i : i;
                var part = new Rectangle(bounds.x + index % 2 * half, bounds.y + index / 2 * half, half, half);
                var actual = render(painter, part, scale);
                assertArrayEquals(pixels(whole.getSubimage(part.x - bounds.x, part.y - bounds.y, half, half)),
                        pixels(actual), "Масштаб " + scale + " часть " + index);
            }
        }
        var crop = new Rectangle(at - half / 2, at - half / 2, half, half);
        assertArrayEquals(pixels(whole.getSubimage(crop.x - bounds.x, crop.y - bounds.y, half, half)),
                pixels(render(painter, crop, scale)));
    }

    @Test
    void allThreeScenesHaveWetCentresAndDryNeighboursAndTrueTripleScale() {
        for (int mode = 0; mode < 3; mode++) {
            var geometry = RiverCases.geometry(RiverCases.reference(mode));
            var painter = new RiverRenderer(new RiverLandscapeField(geometry));
            var bounds = new Rectangle(0, 0, 576, 360);
            var normal = render(painter, bounds, 1);
            var triple = render(painter, new Rectangle(0, 0, 1728, 1080), 3);
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 16; x++) {
                    var cell = new Cell(x, y);
                    var terrain = geometry.topology().geography().terrain(cell);
                    int px = x * 36 + 18;
                    int py = y * 36 + 18;
                    if (terrain == Terrain.RIVER || terrain == Terrain.WATER) {
                        assertTrue(wet(normal.getRGB(px, py)), "Вода " + cell + " сцена " + mode);
                        assertTrue(wet(triple.getRGB(px * 3 + 1, py * 3 + 1)));
                    } else {
                        assertFalse(wet(normal.getRGB(px, py)), "Суша " + cell + " сцена " + mode);
                    }
                }
            }
        }
    }

    @Test
    void seaOnlyExactAndCancellationDoesNotChangePen() {
        var map = new WorldMapBuilder(64);
        for (int y = 3; y < 7; y++) {
            for (int x = 3; x < 7; x++) {
                map.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var geometry = RiverCases.geometry(map.build());
        var painter = new RiverRenderer(new RiverLandscapeField(geometry));
        var bounds = new Rectangle(3 * 36 - 15, 3 * 36 - 15, 180, 180);
        var old = image(bounds);
        var g = old.createGraphics();
        var plan = new RiverRenderPlan(plan(bounds, 1));
        try {
            configure(g, bounds, 1);
            new WaterRenderer(new WaterTopology(geometry.topology().geography()))
                    .draw(g, new WaterRenderPlan(plan.shore()));
            var transform = g.getTransform();
            g.setColor(Color.ORANGE);
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> painter.draw(g, plan));
            } finally {
                Thread.interrupted();
            }
            assertEquals(transform, g.getTransform());
            assertEquals(Color.ORANGE, g.getColor());
        } finally {
            g.dispose();
        }
        assertArrayEquals(pixels(old), pixels(render(painter, bounds, 1)));
    }

    private static BufferedImage render(RiverRenderer painter, Rectangle bounds, double scale) {
        var target = image(bounds);
        var g = target.createGraphics();
        try {
            configure(g, bounds, scale);
            painter.draw(g, new RiverRenderPlan(plan(bounds, scale)));
        } finally {
            g.dispose();
        }
        return target;
    }

    private static BufferedImage image(Rectangle bounds) {
        return new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    private static ShorePlan plan(Rectangle bounds, double scale) {
        // Ореол не привязан к размерам тестового кадра, ровно как в растеризаторе.
        int margin = (int) Math.ceil(12 / scale);
        return new ShorePlan((int) Math.floor(bounds.x / scale) - margin,
                (int) Math.floor(bounds.y / scale) - margin,
                (int) Math.ceil((bounds.x + bounds.width) / scale) + margin + 1,
                (int) Math.ceil((bounds.y + bounds.height) / scale) + margin + 1);
    }

    private static void configure(Graphics2D pen, Rectangle bounds, double scale) {
        pen.setColor(new Color(GROUND));
        pen.fillRect(0, 0, bounds.width, bounds.height);
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        pen.translate(-bounds.x, -bounds.y);
        pen.scale(scale * 36, scale * 36);
    }

    private static boolean wet(int rgb) {
        return (rgb & 255) > (rgb >>> 16 & 255) && (rgb >>> 8 & 255) > (rgb >>> 16 & 255);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
