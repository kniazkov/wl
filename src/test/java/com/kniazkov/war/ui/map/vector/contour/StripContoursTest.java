package com.kniazkov.war.ui.map.vector.contour;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнивает настоящую заливку Java2D, а не только вершины пути. */
class StripContoursTest {
    private static final List<Double> SCALES = List.of(.25, .5, .75, 1., 1.2349, 1.25, 1.5, 1.75, 2., 3.);
    private static final ContourRegion REGION = new ContourRegion(-48, -50, 175, 360);

    @Test
    void exactWholeStripsAndReverseOnNegativeCoordinatesWithNonuniformBackground() {
        for (double scale : SCALES) {
            var samples = List.<ContourSample>of(
                    (x, y) -> Math.sin(x * .033) + Math.cos(y * .028) + .5 * Math.sin((x + y) * .077),
                    (x, y) -> Math.hypot(x - 35, y - 12) < 65 && Math.hypot(x - 35, y - 12) > 20 ? 1 : -1,
                    (x, y) -> (x + y & 1) == 0 ? .6 + .3 * Math.sin(x * .17) : -.7 + .3 * Math.cos(y * .2));
            for (var sample : samples) {
                var whole = render(sample, scale, Mode.WHOLE);
                assertArrayEquals(whole, render(sample, scale, Mode.STRIPS), "Масштаб " + scale);
                assertArrayEquals(whole, render(sample, scale, Mode.REVERSE), "Масштаб " + scale);
            }
        }
    }

    @Test
    void stateSignedLevelsAndCancellationDoNotChangeCallerPen() {
        var image = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.translate(30.25, 31.5);
            g.scale(.75, 1.25);
            g.clip(new Rectangle(-10, -5, 100, 80));
            g.setColor(Color.CYAN);
            g.setComposite(AlphaComposite.SrcOver.derive(.43f));
            var transform = g.getTransform();
            var clip = g.getClipBounds();
            var composite = g.getComposite();
            var grid = new ContourGrid(REGION, (x, y) -> -1, -1, .5, 0);
            StripContours.draw(g, grid);
            assertEquals(transform, g.getTransform());
            assertEquals(clip, g.getClipBounds());
            assertEquals(composite, g.getComposite());
            assertEquals(Color.CYAN, g.getColor());
            assertTrue(image.getRGB(50, 70) != 0);
            cancel(g);
            assertEquals(transform, g.getTransform());
            assertEquals(clip, g.getClipBounds());
        } finally {
            g.dispose();
        }
    }

    private static void cancel(Graphics2D g) {
        var reads = new AtomicInteger();
        var grid = new ContourGrid(REGION, (x, y) -> {
            if (reads.incrementAndGet() == 100) {
                Thread.currentThread().interrupt();
            }
            return 1;
        }, 1, .5, 0);
        try {
            assertThrows(CancellationException.class, () -> StripContours.draw(g, grid));
            assertTrue(reads.get() >= 100);
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void unsupportedTransformsRejectedBeforeSamplingAndEmptyFieldStaysEmpty() {
        var image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        var grid = new ContourGrid(new ContourRegion(0, 0, 10, 10), (x, y) -> 0, 1, 0, -1);
        try {
            StripContours.draw(g, grid);
            assertEquals(0, image.getRGB(5, 5));
            g.scale(.125, 1);
            assertThrows(IllegalArgumentException.class, () -> StripContours.draw(g, grid));
            g.scale(8, 1);
            g.shear(.1, 0);
            assertThrows(IllegalArgumentException.class, () -> StripContours.draw(g, grid));
        } finally {
            g.dispose();
        }
    }

    @Test
    void fixedBoundAndCanonicalHalfOpenCoreWithExtremeCoordinates() {
        var full = new ContourRegion(-123, -456, ContourRegion.MAX_SIDE, ContourRegion.MAX_SIDE);
        var plan = new ContourStripPlan(full);
        int last = full.top();
        for (int i = 0; i < plan.count(); i++) {
            assertEquals(last, plan.start(i));
            assertTrue(plan.part(i).height() <= 329);
            assertTrue(Contour.scratchBytes(plan.part(i)) <= plan.scratchBytes());
            last = plan.end(i);
        }
        assertEquals(full.top() + full.height() - 1, last);
        assertEquals(1, new ContourStripPlan(new ContourRegion(0, 0, 3, 257)).count());
        assertEquals(1, new ContourStripPlan(new ContourRegion(0, Integer.MAX_VALUE, 1, 1)).count());
        assertEquals(1, new ContourStripPlan(new ContourRegion(0, Integer.MIN_VALUE, 2, 2)).count());
        assertThrows(IndexOutOfBoundsException.class, () -> plan.part(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> plan.part(plan.count()));
    }

    @Test
    void maximumWidthCheckerboardOneStripeFitsReservedPathAndRenders() {
        var region = new ContourRegion(-143, -36, ContourRegion.MAX_SIDE, 329);
        var plan = new ContourStripPlan(region);
        var part = plan.part(1);
        var sample = (ContourSample) (x, y) -> (x + y & 1) == 0 ? 1 : -1;
        var grid = new ContourGrid(part, sample, 1, 0, -1);
        var result = Contour.trace(grid);
        long segments = (long) result.edges() + result.rings();
        assertTrue(9 * segments <= plan.scratchBytes());
        assertTrue(result.edges() > 900_000);
        var image = new BufferedImage((region.width() + 3) / 4, (region.height() + 3) / 4,
                BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(-region.left() * .25, -region.top() * .25);
            g.scale(.25, .25);
            g.setColor(Color.CYAN);
            // Нельзя помещать весь путь и другую полосу одновременно.
            g.fill(result.path());
            assertTrue(image.getRGB(30, 30) != 0);
        } finally {
            g.dispose();
        }
    }

    private static int[] render(ContourSample sample, double scale, Mode mode) {
        int width = (int) Math.ceil(REGION.width() * scale) + 10;
        int height = (int) Math.ceil(REGION.height() * scale) + 10;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setPaint(new GradientPaint(0, 0, new Color(0x526b89), width, height, new Color(0xa8bc6f)));
            g.fillRect(0, 0, width, height);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.translate(-REGION.left() * scale + 4.25, -REGION.top() * scale + 3.5);
            g.scale(scale, scale);
            g.clip(new Rectangle(REGION.left() + 2, REGION.top() + 1, REGION.width() - 3, REGION.height() - 3));
            for (int layer = 0; layer < 3; layer++) {
                g.setColor(new Color(0x553e96 + layer * 0x1f1307));
                g.setComposite(AlphaComposite.SrcOver.derive(.38f + layer * .1f));
                var grid = new ContourGrid(REGION, sample, 1, layer * .11, -1);
                draw(g, grid, mode);
            }
        } finally {
            g.dispose();
        }
        return image.getRGB(0, 0, width, height, null, 0, width);
    }

    private static void draw(Graphics2D g, ContourGrid grid, Mode mode) {
        if (mode == Mode.WHOLE) {
            g.fill(Contour.trace(grid).path());
        } else if (mode == Mode.STRIPS) {
            StripContours.draw(g, grid);
        } else {
            var plan = new ContourStripPlan(grid.region());
            for (int index = plan.count() - 1; index >= 0; index--) {
                StripContours.draw(g, grid, plan, index, g.getTransform());
            }
        }
    }

    private enum Mode {
        WHOLE, STRIPS, REVERSE
    }
}
