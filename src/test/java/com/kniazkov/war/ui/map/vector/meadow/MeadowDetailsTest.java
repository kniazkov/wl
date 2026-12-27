package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeadowDetailsTest {
    private static final int SIZE = 160;
    private static final double X = 79.3;
    private static final double Y = 80.7;

    @Test
    void compactCatalogReusesFixedShapesAndSingleShadows() {
        assertEquals(64, MeadowDetails.sampleCount());
        var distinct = Collections.newSetFromMap(new IdentityHashMap<MeadowDetail, Boolean>());
        int parts = 0;
        for (int id = 0; id < MeadowDetails.sampleCount(); id++) {
            var sample = MeadowDetails.sample(id);
            assertSame(sample, MeadowDetails.sample(id));
            assertEquals(1, sample.shadows());
            assertTrue(sample.partCount() >= 3 && sample.partCount() <= 20);
            if (distinct.add(sample)) {
                parts += sample.partCount();
            }
        }
        assertEquals(43, distinct.size());
        assertTrue(parts < 600);
        assertThrows(IndexOutOfBoundsException.class, () -> MeadowDetails.id(DetailFamily.GRASS, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> MeadowDetails.id(DetailFamily.GRASS, 8));
    }

    @Test
    void everyTransformedSilhouetteIsEntirelyInsideBounds() {
        for (int id = 0; id < MeadowDetails.sampleCount(); id++) {
            var sample = MeadowDetails.sample(id);
            for (double degrees : List.of(-137.0, -31.0, 0.0, 79.0, 165.0)) {
                for (double scale : List.of(0.65, 1.0, 1.48)) {
                    for (double ratio : List.of(0.25, 1.0, 1.25, 2.0, 3.0)) {
                        check(sample, Math.toRadians(degrees), scale, ratio);
                    }
                }
            }
        }
    }

    @Test
    void allFamiliesRepeatExactlyAndPreserveCallerGraphics() {
        for (int id = 0; id < MeadowDetails.sampleCount(); id++) {
            var sample = MeadowDetails.sample(id);
            var first = render(sample, Math.PI / 3, 1.1, 3);
            assertArrayEquals(pixels(first), pixels(render(sample, Math.PI / 3, 1.1, 3)));
        }
    }

    @Test
    void foliageIncludingStalkInflorescencesIsGreen() {
        for (var family : List.of(DetailFamily.GRASS, DetailFamily.DOCK, DetailFamily.SPRIG, DetailFamily.STALK,
                DetailFamily.CLOVER)) {
            for (int variant = 0; variant < MeadowDetails.VARIANTS; variant++) {
                var image = render(MeadowDetails.sample(MeadowDetails.id(family, variant)), 0, 1, 3);
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) {
                        var color = new Color(image.getRGB(x, y), true);
                        if (color.getAlpha() > 40) {
                            assertTrue(color.getGreen() >= color.getRed() && color.getGreen() >= color.getBlue());
                        }
                    }
                }
            }
        }
    }

    private static void check(MeadowDetail sample, double angle, double scale, double ratio) {
        var image = render(sample, angle, scale, ratio);
        var bounds = sample.bounds(0, 0, scale, angle);
        double device = RasterScale.CELL_PIXELS * ratio;
        int left = (int) Math.floor(X + device * bounds.left());
        int right = (int) Math.ceil(X + device * bounds.right());
        int top = (int) Math.floor(Y + device * bounds.top());
        int bottom = (int) Math.ceil(Y + device * bounds.bottom());
        assertTrue(left > 0 && top > 0 && right < SIZE && bottom < SIZE);
        int[] data = pixels(image);
        int count = 0;
        for (int index = 0; index < data.length; index++) {
            if ((data[index] >>> 24) != 0) {
                int x = index % SIZE;
                int y = index / SIZE;
                assertTrue(x >= left && x < right && y >= top && y < bottom,
                        "Пиксель вне полного контура: " + x + "," + y);
                count++;
            }
        }
        assertTrue(count > 0);
    }

    private static BufferedImage render(MeadowDetail sample, double angle, double scale, double ratio) {
        var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.translate(X, Y);
            g.scale(RasterScale.CELL_PIXELS * ratio, RasterScale.CELL_PIXELS * ratio);
            var old = new AffineTransform(g.getTransform());
            g.setColor(Color.MAGENTA);
            sample.draw(g, 0, 0, scale, angle);
            assertEquals(old, g.getTransform());
            assertEquals(Color.MAGENTA, g.getColor());
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }
}
