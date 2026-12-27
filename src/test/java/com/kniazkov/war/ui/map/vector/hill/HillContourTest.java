package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HillContourTest {
    @Test
    void allPinnedLevelsMatchIndependentVisibleContourSegments() throws NoSuchAlgorithmException {
        for (int mode = 0; mode < 3; mode++) {
            var field = HillOracleFixtures.cases().get(mode).field();
            var plan = new HillProjectionPlan(-4, -4, 581, 365, (int) Math.ceil(field.maxHeight()) + 2);
            var projection = new HillProjector(field).project(plan);
            for (var band : ContourOracleFixtures.scene(mode)) {
                var contour = HillContours.contour(projection, band.direction(), band.level());
                var segments = segments(contour.path().getPathIterator(null));
                assertEquals(band.count(), segments.size(), band.toString());
                var hash = MessageDigest.getInstance("SHA-256")
                        .digest(String.join("\n", segments).getBytes(StandardCharsets.UTF_8));
                assertEquals(band.digest(), HexFormat.of().formatHex(hash), band.toString());
                assertTrue(contour.edges() + contour.rings() <= Contour.capacity(contour.edges()));
            }
        }
    }

    private static List<String> segments(PathIterator iterator) {
        var result = new ArrayList<String>();
        var coordinates = new double[6];
        Point first = null;
        Point previous = null;
        while (!iterator.isDone()) {
            int segment = iterator.currentSegment(coordinates);
            if (segment == PathIterator.SEG_MOVETO) {
                first = Point.at(coordinates);
                previous = first;
            } else if (segment == PathIterator.SEG_LINETO) {
                var point = Point.at(coordinates);
                append(result, previous, point);
                previous = point;
            } else {
                assertEquals(PathIterator.SEG_CLOSE, segment);
                append(result, previous, first);
            }
            iterator.next();
        }
        result.sort(String::compareTo);
        return result;
    }

    private static void append(List<String> result, Point a, Point b) {
        if (a.inView() && b.inView()) {
            result.add(a.compareTo(b) <= 0 ? a + "," + b : b + "," + a);
        }
    }

    private record Point(int x, int y) implements Comparable<Point> {
        static Point at(double[] coordinates) {
            return new Point((int) Math.round(coordinates[0] * 10), (int) Math.round(coordinates[1] * 10));
        }

        boolean inView() {
            return x >= 0 && x <= 5760 && y >= 0 && y <= 3600;
        }

        @Override
        public int compareTo(Point other) {
            return x == other.x ? Integer.compare(y, other.y) : Integer.compare(x, other.x);
        }

        @Override
        public String toString() {
            return x + "," + y;
        }
    }

    @Test
    void saddleConnectionsAndCompleteRingsFollowAsymptoticDecider() {
        var split = grid(0.3f, -0.4f, 0.3f, -0.4f);
        var joined = grid(0.7f, -0.1f, 0.7f, -0.1f);
        assertEquals(15, split.crossings(1, 1));
        assertEquals(15, joined.crossings(1, 1));
        assertEquals(3, split.paired(1, 1, 0));
        assertEquals(1, joined.paired(1, 1, 0));
        var a = Contour.trace(split);
        var b = Contour.trace(joined);
        assertEquals(2, a.rings());
        assertEquals(1, b.rings());
        assertEquals(8, a.edges());
        assertEquals(8, b.edges());
    }

    private static ContourGrid grid(float p, float q, float r, float s) {
        var plan = new HillProjectionPlan(0, 0, 4, 4, 2);
        var buffer = new HillProjectionBuffer(16);
        buffer.shade(plan.index(1, 1), p);
        buffer.shade(plan.index(2, 1), q);
        buffer.shade(plan.index(2, 2), r);
        buffer.shade(plan.index(1, 2), s);
        return HillContours.grid(buffer.publish(plan), 1, 0.1);
    }

    @Test
    void compoundLevelDoesNotMultiplyAlphaAndFullSequenceUsesPinnedOpacities() {
        var plan = new HillProjectionPlan(0, 0, 16, 16, 2);
        var buffer = new HillProjectionBuffer(16 * 16);
        for (int y = 1; y < 15; y++) {
            for (int x = 1; x < 15; x++) {
                buffer.shade(plan.index(x, y), 0.5f);
            }
        }
        var actual = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = actual.createGraphics();
        try {
            pen.scale(36, 36);
            HillContours.draw(pen, buffer.publish(plan));
        } finally {
            pen.dispose();
        }
        var expected = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB_PRE);
        var reference = expected.createGraphics();
        try {
            reference.setColor(new Color(0xE7F271));
            for (int j = 1; j <= 7; j++) {
                reference.setComposite(AlphaComposite.SrcOver.derive((float) (Math.round(10000.0 / (15 - j))
                        / 10000.0)));
                reference.fillRect(0, 0, 16, 16);
            }
        } finally {
            reference.dispose();
        }
        assertEquals(expected.getRGB(8, 8), actual.getRGB(8, 8));
        assertEquals(0.0714f, HillContours.opacity(1));
        assertEquals(0.25f, HillContours.opacity(11));
        assertEquals(0.5 / 14, HillContours.threshold(1));
        assertEquals(10.5 / 14, HillContours.threshold(11));
    }

    @Test
    void cancellationIsCheckedDuringContourTraversal() {
        var grid = grid(0.3f, -0.4f, 0.3f, -0.4f);
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> Contour.trace(grid));
        } finally {
            Thread.interrupted();
        }
    }
}
