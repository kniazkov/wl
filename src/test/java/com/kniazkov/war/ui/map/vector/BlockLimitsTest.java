package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.ui.desk.GamePanel;
import com.kniazkov.war.ui.desk.Preferences;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Физическая сетка, границы области и действующее перо Swing. */
final class BlockLimitsTest {
    @Test
    void boundedWorkAndIndependentBufferEvenOnLargestMapAndWithMaximumHalo() {
        var scale = new RasterScale(2, 2);
        var seen = new ArrayList<WorldBounds>();
        var samples = new ArrayList<Integer>();
        var rasterizer = new BlockRasterizer(RasterFixture.scene(256), (g, geometry, area, figures) -> {
            assertEquals(256, geometry.size());
            seen.add(area);
            figures.forEach(figure -> samples.add(figure.sample()));
            RasterFixture.draw(g, geometry, area, figures);
        }, new RasterPadding(8, 64));
        for (int size : List.of(64, 128, 256)) {
            var renderer = new BlockRasterizer(RasterFixture.scene(size), RasterFixture::draw,
                    new RasterPadding(8, 64));
            var plan = renderer.plan(size / 16 - 1, size / 16 - 1, scale);
            assertEquals(size * 72, plan.interior().right());
            assertEquals(1152, plan.interior().width());
            assertEquals(2432, plan.padded().width());
            assertEquals(4L * (1152L * 1152 + 2432L * 2432), plan.pixelBytes());
        }
        var plan = rasterizer.plan(0, 0, scale);
        var block = rasterizer.rasterize(0, 0, scale);
        assertEquals(List.of(plan.area()), seen);
        assertTrue(samples.containsAll(List.of(RasterFixture.SHADOW, RasterFixture.LINE,
                RasterFixture.PEAK, RasterFixture.CROWN)));
        assertFalse(samples.contains(RasterFixture.FAR));
        assertEquals(1152, block.image().getWidth());
        assertEquals(1152, block.image().getHeight());
        assertEquals(1152 * 1152, ((DataBufferInt) block.image().getRaster().getDataBuffer()).getSize());
        assertEquals(null, block.image().getRaster().getParent());
        assertThrows(IndexOutOfBoundsException.class, () -> rasterizer.plan(16, 0, scale));
        assertThrows(IndexOutOfBoundsException.class, () -> rasterizer.plan(-1, 0, scale));
        assertThrows(IllegalArgumentException.class, () -> new RasterPadding(64, 4));
        assertThrows(IllegalArgumentException.class, () -> new RasterPadding(2, 0));
    }

    @Test
    void fractionalWidthsShareRoundedWorldEdgesAndDrawThroughFractionalTransformOnlyOnce() {
        var scale = new RasterScale(1.2349, 1.11111111);
        var rasterizer = new BlockRasterizer(RasterFixture.scene(64), RasterFixture::draw, RasterPadding.DEFAULT);
        var left = rasterizer.plan(0, 0, scale).interior();
        var right = rasterizer.plan(1, 0, scale).interior();
        assertEquals(left.right(), right.left());
        assertEquals(scale.edgeX(32), right.right());
        assertNotEquals(left.width() * 2, right.right());
        var block = rasterizer.rasterize(0, 0, scale);
        var actual = surface(left.width() + 80, left.height() + 80);
        var reference = surface(actual.getWidth(), actual.getHeight());
        var g = actual.createGraphics();
        var expected = reference.createGraphics();
        try {
            g.translate(7.35, 11.65);
            g.scale(scale.x(), scale.y());
            g.translate(5.75, 4.1);
            g.clip(new Rectangle2D.Double(6.3, 7.1, 350, 314));
            var transform = g.getTransform();
            var clip = g.getClipBounds();
            var hints = g.getRenderingHints();
            expected.clip(transform.createTransformedShape(g.getClip()));
            expected.drawImage(block.image(), (int) Math.round(transform.getTranslateX()),
                    (int) Math.round(transform.getTranslateY()), null);
            block.draw(g);
            assertEquals(transform, g.getTransform());
            assertEquals(clip, g.getClipBounds());
            assertEquals(hints, g.getRenderingHints());
        } finally {
            g.dispose();
            expected.dispose();
        }
        assertArrayEquals(pixels(reference), pixels(actual));
    }

    @Test
    void worldCornersAndWiderWindowKeepOutsidePixelsUntouched() {
        var scale = new RasterScale(1.25, 1.25);
        var rasterizer = new BlockRasterizer(RasterFixture.scene(64), RasterFixture::draw, RasterPadding.DEFAULT);
        var right = rasterizer.rasterize(3, 3, scale);
        var left = rasterizer.rasterize(0, 0, scale);
        int worldWidth = scale.edgeX(64);
        int margin = 17;
        var image = surface(worldWidth + 2 * margin, 2 * margin + right.bounds().height());
        var g = image.createGraphics();
        try {
            g.translate(margin, margin - right.bounds().top());
            g.scale(scale.x(), scale.y());
            right.draw(g);
            assertNotEquals(Color.CYAN.getRGB(), image.getRGB(margin + worldWidth - 1, margin + 5));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(margin + worldWidth, margin + 5));
            assertEquals(Color.CYAN.getRGB(), image.getRGB(margin + worldWidth - 1, margin - 1));
            g.translate(0, right.bounds().top() / scale.y());
            left.draw(g);
            assertEquals(Color.CYAN.getRGB(), image.getRGB(margin - 1, margin + 5));
            assertNotEquals(Color.CYAN.getRGB(), image.getRGB(margin, margin + 5));
        } finally {
            g.dispose();
        }
    }

    @Test
    void actualGamePanelPenHasFinalDeviceScaleNotSystemTimesPreferenceAgain() throws Exception {
        EventQueue.invokeAndWait(() -> {
            var panel = new GamePanel();
            panel.setSize(1152, 600);
            panel.configure(new Preferences("ru", false, 150));
            var seen = new AtomicReference<RasterScale>();
            var renderer = new BlockRasterizer(RasterFixture.scene(64), RasterFixture::draw, RasterPadding.DEFAULT);
            panel.showPage(sheet -> {
                var scale = RasterScale.from(sheet.pen());
                seen.set(scale);
                var block = renderer.rasterize(0, 0, scale);
                assertEquals(864, block.image().getWidth());
                block.draw(sheet.pen());
            });
            var image = surface(2304, 1200);
            var g = image.createGraphics();
            try {
                g.scale(2, 2);
                panel.paint(g);
                assertEquals(new RasterScale(1.5, 1.5), seen.get());
                assertEquals(RasterFixture.GROUND.getRGB(), image.getRGB(2, 2));
                assertThrows(IllegalArgumentException.class, () -> new RasterScale(Double.NaN, 1));
                assertThrows(IllegalArgumentException.class, () -> new RasterScale(0.1, 1));
                g.shear(0.1, 0);
                assertThrows(IllegalArgumentException.class, () -> RasterScale.from(g));
            } finally {
                g.dispose();
            }
        });
    }

    private static BufferedImage surface(int width, int height) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(Color.CYAN);
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
