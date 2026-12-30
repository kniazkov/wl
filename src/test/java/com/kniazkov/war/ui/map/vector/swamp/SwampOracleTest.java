package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import java.awt.geom.PathIterator;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Все исходные Float32 значения и все пятнадцать замкнутых изолиний трёх макетов. */
final class SwampOracleTest {
    @Test
    void allSourceFieldsMatchIndependentJavascript() throws IOException, NoSuchAlgorithmException {
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            var field = SwampReference.field(mode);
            for (var material : SwampMaterial.values()) {
                actual.add(mode + "\t" + material + "\t" + fieldDigest(field, material));
            }
        }
        assertEquals(SwampReference.lines("fields.tsv"), actual);
    }

    @Test
    void all45SourceBandsMatchPaletteAndSegments() throws IOException, NoSuchAlgorithmException {
        var actual = new ArrayList<String>();
        var region = new ContourRegion(-4, -4, 585, 369);
        for (int mode = 0; mode < 3; mode++) {
            var field = SwampReference.field(mode);
            int index = 0;
            for (var band : SwampBand.bands()) {
                var contour = Contour.trace(band.grid(region, field));
                actual.add(mode + "\t" + index++ + "\t" + describe(band) + "\t" + contourDigest(contour));
            }
        }
        assertEquals(45, actual.size());
        assertEquals(SwampReference.lines("contours.tsv"), actual);
    }

    private static String fieldDigest(SwampField field, SwampMaterial material) throws NoSuchAlgorithmException {
        var plan = field.plan();
        var bytes = ByteBuffer.allocate(4 * plan.width() * plan.height()).order(ByteOrder.LITTLE_ENDIAN);
        int positive = 0;
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                float value = field.at(material, x, y);
                bytes.putFloat(value);
                positive += value > 0 ? 1 : 0;
            }
        }
        return digest(bytes.array()) + "\t" + positive;
    }

    private static String describe(SwampBand band) {
        var hex = HexFormat.of();
        return band.material() + "\t" + hex.toHexDigits(Double.doubleToRawLongBits(band.level()))
                + "\t" + hex.toHexDigits(band.color().getRGB() & 0xffffff, 6)
                + "\t" + hex.toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static String contourDigest(Contour.Result result) throws NoSuchAlgorithmException {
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
        return segments.size() + "\t" + result.rings() + "\t"
                + digest(String.join("\n", segments).getBytes(StandardCharsets.UTF_8));
    }

    private static String digest(byte[] bytes) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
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
