package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import java.awt.geom.PathIterator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимый числовой oracle всех 180 заливок закреплённого river.html. */
class RiverContourOracleTest {
    @Test
    void allOriginalBandsMatchOrderedPaletteThresholdOpacityAndClosedSegments() throws IOException,
            NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/river/contours.tsv"))) {
            expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var actual = new ArrayList<String>();
        var region = new ContourRegion(-4, -4, 43, 35);
        for (int mode = 0; mode < 3; mode++) {
            collect(actual, mode, region);
        }
        assertEquals(180, actual.size());
        assertEquals(expected, actual);
    }

    private static void collect(List<String> result, int mode, ContourRegion region)
            throws NoSuchAlgorithmException {
        int index = 0;
        for (var band : RiverContourBand.bands()) {
            var contour = Contour.trace(band.grid(region, (x, y) -> synthetic(mode, band.material(), x + 4, y + 4)));
            result.add(mode + "\t" + index++ + "\t" + description(band) + "\t" + digest(contour));
        }
    }

    private static float synthetic(int mode, RiverMaterial material, int x, int y) {
        // Независимый JS contour() получает эти же детерминированные Float32
        // поля с множеством седловин и небольших замкнутых колец.
        int raw = (x * 17 + y * 29 + x * y * 3 + material.ordinal() * 11 + mode * 19) % 101;
        return (float) (raw / 100.0 * (material == RiverMaterial.DEPTH ? 180 : 1));
    }

    private static String description(RiverContourBand band) {
        var hex = HexFormat.of();
        return band.material().name() + "\t" + hex.toHexDigits(Double.doubleToRawLongBits(band.level()))
                + "\t" + hex.toHexDigits(band.color().getRGB() & 0xffffff, 6)
                + "\t" + hex.toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static String digest(Contour.Result result) throws NoSuchAlgorithmException {
        var segments = new ArrayList<String>();
        var iterator = result.path().getPathIterator(null);
        var coordinates = new double[6];
        Point first = null;
        Point last = null;
        while (!iterator.isDone()) {
            int kind = iterator.currentSegment(coordinates);
            if (kind == PathIterator.SEG_MOVETO) {
                first = Point.at(coordinates);
                last = first;
            } else if (kind == PathIterator.SEG_LINETO) {
                var next = Point.at(coordinates);
                segments.add(segment(last, next));
                last = next;
            } else {
                assertEquals(PathIterator.SEG_CLOSE, kind);
                segments.add(segment(last, first));
            }
            iterator.next();
        }
        segments.sort(String::compareTo);
        var bytes = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", segments).getBytes(StandardCharsets.UTF_8));
        return segments.size() + "\t" + result.rings() + "\t" + HexFormat.of().formatHex(bytes);
    }

    private static String segment(Point a, Point b) {
        return a.compareTo(b) <= 0 ? a + "," + b : b + "," + a;
    }

    private record Point(int x, int y) implements Comparable<Point> {
        static Point at(double[] coordinates) {
            return new Point((int) Math.round(coordinates[0] * 10), (int) Math.round(coordinates[1] * 10));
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
}
