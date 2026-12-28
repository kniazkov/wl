package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Сравнение всех цветов и вершин с независимым исходным woodland() и реальные границы заливки. */
class TreeCatalogTest {
    @Test
    void all24FormsAreExactOrderedPathsFromOriginalJavaScript() throws Exception {
        var resource = TreeCatalogTest.class.getResourceAsStream("/forest/gallery.tsv");
        try (var reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            var lines = reader.lines().toList();
            assertEquals(24, TreeCatalog.size());
            assertEquals(TreeCatalog.size(), lines.size());
            for (int i = 0; i < TreeCatalog.size(); i++) {
                var sample = TreeCatalog.sample(i);
                assertSame(sample, TreeCatalog.sample(i));
                assertEquals(i >= TreeCatalog.FAMILY_SIZE, sample.conifer());
                var stats = new Stats();
                sample.visit(stats::part);
                assertEquals(sample.partCount(), stats.parts);
                assertEquals(lines.get(i), stats.line(i));
            }
        }
    }

    @Test
    void allTransformedShapesFitCompleteAntialiasBoundsAtEveryScale() {
        for (int id = 0; id < TreeCatalog.size(); id++) {
            var sample = TreeCatalog.sample(id);
            for (double ratio : List.of(.25, .5, .75, 1., 1.2349, 1.25, 1.5, 1.75, 2., 3.)) {
                for (double angle : List.of(0., .37, -1.2)) {
                    for (double scale : List.of(.45, 1., 1.24)) {
                        pixelsInside(sample, ratio, angle, scale);
                    }
                }
            }
        }
    }

    @Test
    void interleavedSharedSampleDrawsRemainPixelIdentical() {
        for (int i = 0; i < TreeCatalog.size(); i++) {
            var sample = TreeCatalog.sample(i);
            var pose = new Pose(108, .37, 1.05, 1.2, 1.3, 256);
            var first = paint(sample, pose);
            paint(TreeCatalog.sample((i + 7) % TreeCatalog.size()), pose);
            var second = paint(sample, pose);
            assertArrayEquals(first.getRGB(0, 0, 256, 256, null, 0, 256),
                    second.getRGB(0, 0, 256, 256, null, 0, 256));
        }
    }

    @Test
    void immutableDrawDoesNotMutateCallerAndRejectsInvalidTransforms() {
        var sample = TreeCatalog.sample(0);
        var image = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.translate(4.3, 5.1);
            pen.scale(36, 36);
            pen.setColor(Color.MAGENTA);
            var transform = pen.getTransform();
            sample.draw(pen, 1, 1, 1, 0);
            assertEquals(transform, pen.getTransform());
            assertEquals(Color.MAGENTA, pen.getColor());
            assertThrows(IllegalArgumentException.class, () -> sample.bounds(0, 0, 0, 0));
            assertThrows(IllegalArgumentException.class, () -> sample.bounds(Double.NaN, 0, 1, 0));
            assertThrows(IllegalArgumentException.class, () -> sample.draw(pen, 0, 0, 1, Double.POSITIVE_INFINITY));
            assertThrows(IndexOutOfBoundsException.class, () -> TreeCatalog.sample(24));
        } finally {
            pen.dispose();
        }
    }

    private static void pixelsInside(TreeSample sample, double ratio, double angle, double scale) {
        double physical = ratio * RasterScale.CELL_PIXELS;
        int side = 256;
        double x = side / 2.0 / physical + .017;
        double y = side / 2.0 / physical + .023;
        var bounds = sample.bounds(x, y, scale, angle);
        assertFalse(bounds.empty());
        // Не допускаем усечения тестовым изображением, даже при 3× и повороте.
        assertTrue(bounds.left() >= 0 && bounds.top() >= 0
                && bounds.right() * physical <= side && bounds.bottom() * physical <= side);
        var image = paint(sample, new Pose(physical, angle, scale, x, y, side));
        int count = 0;
        for (int py = 0; py < side; py++) {
            for (int px = 0; px < side; px++) {
                if ((image.getRGB(px, py) >>> 24) == 0) {
                    continue;
                }
                count++;
                assertTrue((px + .5) / physical >= bounds.left() && (px + .5) / physical < bounds.right()
                        && (py + .5) / physical >= bounds.top() && (py + .5) / physical < bounds.bottom());
            }
        }
        assertTrue(count > 0);
    }

    private static BufferedImage paint(TreeSample sample, Pose pose) {
        var image = new BufferedImage(pose.side(), pose.side(), BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.scale(pose.physical(), pose.physical());
            sample.draw(pen, pose.x(), pose.y(), pose.scale(), pose.angle());
        } finally {
            pen.dispose();
        }
        return image;
    }

    private record Pose(double physical, double angle, double scale, double x, double y, int side) {
    }

    private static final class Stats {
        private final StringBuilder canonical = new StringBuilder();
        private int parts;
        private int points;
        private long minX = Long.MAX_VALUE;
        private long minY = Long.MAX_VALUE;
        private long maxX = Long.MIN_VALUE;
        private long maxY = Long.MIN_VALUE;

        void part(Color color, PathIterator path) {
            parts++;
            canonical.append(String.format(Locale.ROOT, "%06x|", color.getRGB() & 0xffffff));
            var point = new double[6];
            while (!path.isDone()) {
                int type = path.currentSegment(point);
                if (type == PathIterator.SEG_CLOSE) {
                    canonical.append("Z;");
                } else {
                    append(type, point);
                }
                path.next();
            }
            canonical.append('\n');
        }

        private void append(int type, double[] point) {
            assertTrue(type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO);
            long x = Math.round(point[0] * 100);
            long y = Math.round(point[1] * 100);
            points++;
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
            canonical.append(type == PathIterator.SEG_MOVETO ? "M:" : "L:").append(x).append(',').append(y).append(';');
        }

        String line(int index) throws NoSuchAlgorithmException {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
            return index + "\t" + parts + "\t" + points + "\t" + minX + "\t" + minY + "\t"
                    + maxX + "\t" + maxY + "\t" + hash;
        }
    }
}
