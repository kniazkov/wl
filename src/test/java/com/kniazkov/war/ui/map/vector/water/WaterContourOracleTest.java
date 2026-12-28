package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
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

/** Независимый числовой oracle исходных 141 заливок из закреплённого water.html. */
class WaterContourOracleTest {
    @Test
    void allOriginalBandsMatchOrderedPaletteThresholdOpacityAndClosedSegments() throws IOException,
            NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/water/contours.tsv"))) {
            expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var actual = new ArrayList<String>();
        var plan = new WaterRenderPlan(new ShorePlan(-4, -4, 581, 365));
        for (int mode = 0; mode < 3; mode++) {
            var fixture = ShoreOracleFixtures.cases().get(mode);
            var line = new Shoreline(fixture.source(), 84615 + 375 * mode);
            collect(actual, mode, line, plan);
        }
        assertEquals(141, actual.size());
        assertEquals(expected, actual);
    }

    private static void collect(List<String> result, int mode, Shoreline line, WaterRenderPlan plan)
            throws NoSuchAlgorithmException {
        var materials = line.materials(plan.shore());
        // Оригинальный oracle предшествует явно документированной защите
        // центров, проливов и устьев (#294). Для него читается исходный double.
        // Реальный художник ниже проверяется отдельно на исправленном поле.
        var values = new float[plan.shore().width() * plan.shore().height()];
        int index = 0;
        for (var material : ShoreMaterial.values()) {
            var sample = original(materials, line, material, values);
            for (var band : WaterContourBand.bands()) {
                if (band.material() == material) {
                    var contour = Contour.trace(band.grid(plan.region(), sample));
                    result.add(mode + "\t" + index++ + "\t" + description(band) + "\t" + digest(contour));
                }
            }
        }
    }

    static ContourSample original(ShoreMaterials materials, Shoreline line, ShoreMaterial material, float[] values) {
        var plan = materials.shore().plan();
        for (int y = plan.top() + 1; y < plan.bottom() - 1; y++) {
            for (int x = plan.left() + 1; x < plan.right() - 1; x++) {
                double distance = line.original(materials.shore().base(), x, y);
                values[plan.index(x, y)] = materials.value(material, x, y, distance);
            }
        }
        return (x, y) -> values[plan.index(x, y)];
    }

    private static String description(WaterContourBand band) {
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
