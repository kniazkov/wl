package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Независимый пиксельный oracle знака, прозрачности и тонкой пены. */
class ShoreDetailClipTest {
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};
    private static final int BACKGROUND = 0xff416e73;

    @Test
    void exactPixelCenterMaskAndAntialiasAtEveryScaleWithNegativeFractionalOffsets() {
        for (double scale : SCALES) {
            var transform = new AffineTransform(scale, 0, 0, scale, 43.375, 26.625);
            var full = image();
            paint(full, transform, ShoreField.Side.EDGE);
            checkSide(full, transform, scale, ShoreField.Side.WATER);
            checkSide(full, transform, scale, ShoreField.Side.LAND);
        }
    }

    private static void checkSide(BufferedImage full, AffineTransform transform, double scale, ShoreField.Side side) {
        var clipped = image();
        paint(clipped, transform, side);
        int changed = 0;
        int fractional = 0;
        for (int y = 0; y < full.getHeight(); y++) {
            for (int x = 0; x < full.getWidth(); x++) {
                double u = (x + .5 - 43.375) / scale;
                double v = (y + .5 - 26.625) / scale;
                int expected = sign(u, v) == side ? full.getRGB(x, y) : BACKGROUND;
                assertEquals(expected, clipped.getRGB(x, y), "Масштаб " + scale + ", " + x + "," + y);
                if (expected != BACKGROUND) {
                    changed++;
                    if (expected != 0xffaabbba) {
                        fractional++;
                    }
                }
            }
        }
        assertTrue(changed > 0 && fractional > 0);
    }

    @Test
    void compoundCapacityIsCheckedBeforeGrowth() {
        var path = new ShoreDetailPath(1);
        for (int i = 0; i < 2; i++) {
            path.moveTo(0, 0);
            path.quadTo(0, 1, 1, 1);
            path.lineTo(1, 0);
            path.close();
        }
        assertThrows(IllegalStateException.class, () -> path.moveTo(2, 2));
        path.reset();
        path.moveTo(2, 2);
        path.lineTo(3, 2);
        path.lineTo(2, 3);
        path.close();
        assertEquals(2, path.path().getBounds2D().getMinX());
    }

    private static ShoreField.Side sign(double x, double y) {
        long u = Math.round(x);
        long v = Math.round(y);
        // Извилистая тонкая граница; отверстие, шахматный saddle, нулевые
        // узлы и номинальное русло далеко от берега.
        if ((u == 0 && Math.floorMod(v, 3) == 0)
                || (x >= 25 && x < 61 && y >= -36 && y < 0)) {
            return ShoreField.Side.EDGE;
        }
        boolean positive = (u - 2 * Math.sin(v / 7.) > 0 || (u < -10 && ((u + v) & 1) == 0))
                && !(u > 10 && u < 18 && v > -7 && v < 8);
        return positive ? ShoreField.Side.WATER : ShoreField.Side.LAND;
    }

    private static BufferedImage image() {
        return new BufferedImage(110, 95, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    private static void paint(BufferedImage image, AffineTransform transform, ShoreField.Side side) {
        var g = image.createGraphics();
        try {
            g.setColor(new Color(BACKGROUND));
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            if (side != ShoreField.Side.EDGE) {
                var clip = new ShoreSideClip(new DeviceBounds(0, 0, image.getWidth(), image.getHeight()),
                        transform, ShoreDetailClipTest::sign, side);
                g.clip(clip.path());
            }
            g.setTransform(transform);
            drawFoam(g, new Color(0xf4fffb), .72f, .0);
            drawFoam(g, new Color(0x174b58), .22f, 1.1);
        } finally {
            g.dispose();
        }
    }

    private static void drawFoam(Graphics2D g, Color color, float alpha, double offset) {
        var path = new Path2D.Float();
        // Полигон шириной менее 3 logical px пересекает кромку, а дальние
        // фигуры проверяют отверстие и русло. AA не должен пропасть у берега.
        for (int y = -20; y <= 60; y += 5) {
            for (int x = -3; x <= 50; x += 7) {
                path.moveTo(x - .4 + offset, y - .3);
                path.lineTo(x + 2.6 + offset, y + 1.1);
                path.lineTo(x + .2 + offset, y + 2.3);
                path.closePath();
            }
        }
        g.setColor(color);
        g.setComposite(AlphaComposite.SrcOver.derive(alpha));
        g.fill(path);
    }
}
