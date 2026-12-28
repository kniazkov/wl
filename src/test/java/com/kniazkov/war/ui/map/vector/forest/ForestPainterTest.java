package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимые точки градиента, порядок теней и один физический рабочий массив. */
class ForestPainterTest {
    private static final WorldBounds AREA = new WorldBounds(0, 0, 4, 4);

    @Test
    void originalThreeStopsAndIndependentSrgbAlphaInterpolation() {
        assertEquals(0xad0c261c, ForestShade.pixel(0));
        assertEquals(0x85112a1c, ForestShade.pixel(.27));
        assertEquals(0x5c162e1c, ForestShade.pixel(.54));
        assertEquals(0x2e1b331c, ForestShade.pixel(.77));
        assertEquals(0, ForestShade.pixel(1));
        assertEquals(0, ForestShade.pixel(1.1));
    }

    @Test
    void allShadowContextsUseSameBoundedRasterAndGlobalPixelCoordinates() {
        var transform = AffineTransform.getScaleInstance(36, 36);
        var scratch = new RasterScratch(transform, AREA);
        var shade = new ForestShadow(2.5, 2.5, .4, .3);
        var first = new ForestShadowPaint(shade, scratch).createContext(null, null, null, transform, null);
        var a = first.getRaster(86, 90, 8, 5);
        int[] pixels = Arrays.copyOf(((DataBufferInt) a.getDataBuffer()).getData(), 40);
        var shifted = AffineTransform.getTranslateInstance(-50, -70);
        shifted.scale(36, 36);
        var second = new ForestShadowPaint(shade, scratch).createContext(null, null, null, shifted, null);
        var b = second.getRaster(36, 20, 8, 5);
        assertSame(a.getDataBuffer(), b.getDataBuffer());
        assertArrayEquals(pixels, Arrays.copyOf(((DataBufferInt) b.getDataBuffer()).getData(), 40));
        first.dispose();
        second.dispose();
        var last = new ForestShadowPaint(new ForestShadow(1, 1, .2, .2), scratch)
                .createContext(null, null, null, transform, null).getRaster(20, 20, 11, 17);
        assertSame(a.getDataBuffer(), last.getDataBuffer());
        assertEquals(144 * 144, ((DataBufferInt) last.getDataBuffer()).getData().length);
    }

    @Test
    void pathAndGradientShareThePhysicalBackingArray() throws ReflectiveOperationException {
        var transform = AffineTransform.getScaleInstance(36, 36);
        var scratch = new RasterScratch(transform, AREA);
        var shade = new ForestShadow(2.5, 2.5, .4, .3);
        var context = new ForestShadowPaint(shade, scratch).createContext(null, null, null, transform, null);
        var gradient = context.getRaster(86, 90, 8, 5);
        context.dispose();
        var image = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try (var paths = new ForestPaths(pen, transform, scratch, AREA,
                List.of(planted(90, 90, 1, 0, 0)))) {
            var field = ForestPaths.class.getDeclaredField("buffer");
            field.setAccessible(true);
            var buffer = (BufferedImage) field.get(paths);
            assertSame(gradient.getDataBuffer(), buffer.getRaster().getDataBuffer());
        } finally {
            pen.dispose();
        }
    }

    @Test
    void twoOverlappingEllipsesAreCompositedExactlyOnce() {
        var tree = planted(90, 90, 1, 0, 0);
        var image = render(List.of(tree));
        // Этот физический пиксель ниже ствола, внутри обоих исходных эллипсов,
        // вдали от их AA границ. Независимое вычисление двух альфа исходника.
        int wide = opacity(Math.hypot(.5 / 13, 4.5 / 9));
        int root = opacity(Math.hypot(1.5 / 7, 2.5 / 3));
        int expected = Math.round(root + wide * (255 - root) / 255.0f);
        int actual = image.getRGB(93, 92) >>> 24;
        assertTrue(Math.abs(expected - actual) <= 1, "Ожидается " + expected + ", а не двойная тень: " + actual);
        assertTrue(actual > wide && actual > root);
    }

    @Test
    void foregroundShadowCannotDarkenOpaqueCrownBehindIt() {
        var back = planted(90, 90, 1, 0, 0);
        var front = planted(96, 91, 1, 12, 6);
        var combined = render(List.of(back, front));
        var backShape = silhouette(back);
        var frontShape = silhouette(front);
        var frontShadow = render(List.of(front));
        int checked = 0;
        for (int y = 0; y < 144; y++) {
            for (int x = 0; x < 144; x++) {
                int color = backShape.getRGB(x, y);
                if (color >>> 24 == 255 && frontShape.getRGB(x, y) >>> 24 == 0
                        && frontShadow.getRGB(x, y) >>> 24 > 10) {
                    assertEquals(color, combined.getRGB(x, y));
                    checked++;
                }
            }
        }
        assertTrue(checked > 0, "Должен быть видимый участок перекрытия теней и непрозрачной кроны");
    }

    @Test
    void equalDepthUsesStableOwnerOrdinalAndPreservesCallerState() {
        var first = planted(90, 90, 1, 0, 0);
        var second = planted(95, 90, 1, 12, 4);
        var geo = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var a = new VectorScene(geo, List.of(first, second)).query(AREA);
        var b = new VectorScene(geo, List.of(second, first)).query(AREA);
        assertEquals(a, b);
        assertArrayEquals(pixels(render(a)), pixels(render(b)));
        // Контроль чувствительности: намеренно нарушенный порядок рисунка
        // отличается. Родной VectorScene всегда передаёт только a == b.
        assertFalse(Arrays.equals(pixels(render(a)), pixels(render(List.of(second, first)))));
        var image = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.scale(36, 36);
            pen.setColor(Color.MAGENTA);
            var transform = pen.getTransform();
            ForestPainter.draw(pen, AREA, a);
            assertEquals(Color.MAGENTA, pen.getColor());
            assertEquals(transform, pen.getTransform());
        } finally {
            pen.dispose();
        }
    }

    private static int opacity(double r) {
        double alpha = r < .54 ? .68 + (.36 - .68) * r / .54 : .36 * (1 - r) / .46;
        return (int) Math.round(alpha * 255);
    }

    private static VectorFigure planted(double x, double y, double scale, int sample, int ordinal) {
        var c = ForestCandidate.at(x, y, scale, sample);
        return c.figure(c.owner(), ordinal);
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private static BufferedImage silhouette(VectorFigure figure) {
        var image = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(36, 36);
            var world = g.getTransform();
            try (var paths = new ForestPaths(g, world, new RasterScratch(world, AREA), AREA, List.of(figure))) {
                paths.tree(figure);
                TreeCatalog.sample(figure.sample()).blockDraw(paths);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static BufferedImage render(List<VectorFigure> figures) {
        var image = new BufferedImage(144, 144, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(36, 36);
            ForestPainter.draw(g, AREA, figures);
        } finally {
            g.dispose();
        }
        return image;
    }
}
