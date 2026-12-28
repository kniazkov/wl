package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.Contour;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет реальные материалы и последовательность полупрозрачных заливок, а не тестовую палитру. */
class WaterRendererTest {
    private static final int GROUND = 0x70a649;

    @Test
    void pinnedThreeActualRepairedScenesHaveExactWholeAndStripCoatsAtNormalAndTripleScale() {
        for (int mode = 0; mode < 3; mode++) {
            var line = new Shoreline(ShoreOracleFixtures.cases().get(mode).source(), 84615 + 375 * mode);
            var plan = new WaterRenderPlan(new ShorePlan(-4, -4, 581, 365));
            for (int scale : List.of(1, 3)) {
                var whole = render(line, plan, new Rectangle(0, 0, 576, 360), scale, true);
                var strips = render(line, plan, new Rectangle(0, 0, 576, 360), scale, false);
                assertArrayEquals(pixels(whole), pixels(strips), "Сцена " + mode + " масштаб " + scale);
                assertTrue(java.util.Arrays.stream(pixels(strips)).anyMatch(pixel -> pixel != (0xff000000 | GROUND)));
            }
        }
    }

    @Test
    void openStraitIslandAndRealMouthRemainWetAndDryCentresRemainDry() {
        var map = new WorldMapBuilder(64);
        for (int x = 0; x < 7; x++) {
            map.terrain(new Cell(x, 2), Terrain.WATER);
            map.terrain(new Cell(x, 3), Terrain.WATER);
        }
        var island = new Cell(3, 2);
        var mouth = new Cell(7, 3);
        map.terrain(island, Terrain.PLAIN).terrain(mouth, Terrain.RIVER).bridge(mouth);
        var world = map.build();
        var topology = new WaterTopology(new LandscapeGeometry(world));
        var line = new Shoreline(topology);
        var plan = new WaterRenderPlan(new ShorePlan(-4, 30, 310, 180));
        var materials = line.materials(plan.shore());
        // Незакрываемый кардинальный проход проходит по центру третьей строки,
        // включая мокрые клетки с обеих сторон острова и вход устья.
        for (int x = 0; x <= 6 * 36 + 18; x++) {
            assertTrue(materials.shore().distance(x, 126) > 0);
        }
        assertTrue(materials.shore().distance(252 + 4, 126) > 0);
        assertTrue(materials.shore().distance(126, 90) < 0);
        assertEquals(Terrain.RIVER, world.terrain(mouth));
        assertTrue(world.hasBridge(mouth));
        var image = render(line, plan, new Rectangle(0, 30, 300, 150), 1, false);
        for (int x = 0; x <= 6 * 36 + 18; x++) {
            assertTrue(wetColor(image.getRGB(x, 126 - 30)), "Пролив " + x);
        }
        assertTrue(wetColor(image.getRGB(256, 126 - 30)));
        assertFalse(wetColor(image.getRGB(126, 90 - 30)));
        assertEquals(0f, materials.value(ShoreMaterial.DEPTH, 126, 90));
    }

    @Test
    void noOpenWaterDrawsNothingAndCancellationDoesNotChangeParentPen() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64)
                .terrain(new Cell(3, 3), Terrain.RIVER).build());
        var renderer = new WaterRenderer(new WaterTopology(geometry));
        var plan = renderer.plan(new WorldBounds(-1, -1, 2, 2));
        assertEquals(0, renderer.scratchBytes(plan));
        var image = new BufferedImage(72, 72, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(Color.ORANGE);
            g.scale(36, 36);
            var transform = g.getTransform();
            renderer.draw(g, plan);
            assertEquals(0, image.getRGB(36, 36));
            assertEquals(transform, g.getTransform());
            assertEquals(Color.ORANGE, g.getColor());
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> renderer.draw(g, plan));
            } finally {
                Thread.interrupted();
            }
        } finally {
            g.dispose();
        }
    }

    private static BufferedImage render(Shoreline line, WaterRenderPlan plan, Rectangle frame,
                                        int scale, boolean whole) {
        var image = new BufferedImage(frame.width * scale, frame.height * scale, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(new Color(GROUND));
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.scale(scale, scale);
            g.translate(-frame.x, -frame.y);
            if (whole) {
                whole(g, line, plan);
            } else {
                g.scale(36, 36);
                new WaterRenderer(line).draw(g, plan);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void whole(Graphics2D pen, Shoreline line, WaterRenderPlan plan) {
        var workspace = line.materials(plan.shore()).workspace();
        for (var material : ShoreMaterial.values()) {
            workspace.withMaterial(material, sample -> {
                for (var band : WaterContourBand.bands()) {
                    if (band.material() == material) {
                        pen.setColor(band.color());
                        pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
                        pen.fill(Contour.trace(band.grid(plan.region(), sample)).path());
                    }
                }
            });
        }
    }

    private static boolean wetColor(int rgb) {
        return (rgb & 255) > (rgb >>> 16 & 255) && (rgb >>> 8 & 255) > (rgb >>> 16 & 255);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
