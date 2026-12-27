package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.Contour;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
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

class MountainContourOracleTest {
    @Test
    void all144OriginalContourBandsMatchSegmentsAndClosureExactly() throws IOException, NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/mountain/contours.tsv"))) {
            expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var actual = new ArrayList<String>();
        int mode = 0;
        for (var fixture : MountainFieldOracleTest.cases()) {
            var painter = painter(mode, fixture);
            var plan = painter.plan(new WorldBounds(-4 / 36.0, -4 / 36.0, 580 / 36.0, 364 / 36.0));
            // Точный эталонный прямоугольник включает внешнюю рамку оригинала.
            assertEquals(585, plan.region().width());
            assertEquals(369, plan.region().height());
            var fields = painter.prepare(plan);
            int i = 0;
            for (var band : MountainContourBand.bands()) {
                var result = band.contour(plan, fields.mask(), fields.contact());
                actual.add(mode + "\t" + i++ + "\t" + digest(result));
            }
            mode++;
        }
        assertEquals(expected, actual);
        assertEquals(144, actual.size());
    }

    static MountainRenderer painter(int mode, MountainOracleFixtures.Fixture fixture) throws IOException {
        var source = MountainFieldOracleTest.source(fixture);
        var road = MountainMaskOracleTest.road(mode);
        var masker = new MountainMasker(source.domain(), source.noise(),
                new MountainScreeOracleTest.Demo(new MountainMaskOracleTest.Demo(fixture, road), road));
        return new MountainRenderer(new MountainProjector(source.field()), masker);
    }

    static String digest(Contour.Result result) throws NoSuchAlgorithmException {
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
                var p = Point.at(coordinates);
                segments.add(segment(last, p));
                last = p;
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

    @Test
    void exactOriginalPaletteThresholdOpacityAndOrder() {
        var bands = MountainContourBand.bands();
        assertEquals(24, bands.size());
        for (int j = 1; j < 7; j++) {
            check(bands.get(j - 1), MountainContourBand.Field.SHADOW, j * .12, 0x1b2b23, .11f);
        }
        for (int j = 1; j < 6; j++) {
            check(bands.get(j + 5), MountainContourBand.Field.TOE, j * .15, 0x716b54, .21f);
        }
        check(bands.get(11), MountainContourBand.Field.BASE, .65, 0x535341, .8f);
        check(bands.get(12), MountainContourBand.Field.BASE, 1, 0x343942, 1);
        int[] palette = {0x43464e, 0x50545c, 0x61636a, 0x707276, 0x828080, 0x93908a,
            0xa4a199, 0xb7b2a6, 0xccc6b6, 0xddd8c8, 0xe3dfd0};
        for (int i = 0; i < palette.length; i++) {
            check(bands.get(i + 13), MountainContourBand.Field.TONE, .10 + i * .085, palette[i], 1);
        }
    }

    private static void check(MountainContourBand band, MountainContourBand.Field field, double level,
                              int rgb, float alpha) {
        assertEquals(field, band.field());
        assertEquals(level, band.level());
        assertEquals(new Color(rgb), band.color());
        assertEquals(alpha, band.opacity());
    }

    @Test
    void overlappingRingsNeverDoubleAlphaAndPaletteDrawsInExactOrder() {
        var plan = new MountainRenderPlan(new MountainScreePlan(new MountainProjectionPlan(0, 0, 24, 24, 1)));
        var mp = plan.scree().contacts().maskPlan();
        var mask = new MountainMask.Buffer(mp);
        for (int y = mp.top(); y < mp.bottom(); y++) {
            for (int x = mp.left(); x < mp.right(); x++) {
                mask.write(mp.index(x, y), x < 12 ? -50 : .8, 0);
            }
        }
        var contact = new MountainContactField.Buffer(plan.scree().contacts());
        var cp = plan.scree().contacts().output();
        for (int i = 0; i < cp.width() * cp.height(); i++) {
            contact.finish(i, 1, 1);
        }
        var image = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.scale(36, 36);
            MountainContours.draw(g, plan, mask.publish(), contact.publish());
        } finally {
            g.dispose();
        }
        assertEquals(expected(false), image.getRGB(6, 12));
        assertEquals(expected(true), image.getRGB(18, 12));
    }

    private static int expected(boolean base) {
        var image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(new Color(0x1b2b23));
            g.setComposite(AlphaComposite.SrcOver.derive(.11f));
            for (int j = 1; j <= 6; j++) {
                g.fillRect(0, 0, 1, 1);
            }
            g.setColor(new Color(0x716b54));
            g.setComposite(AlphaComposite.SrcOver.derive(.21f));
            for (int j = 1; j <= 5; j++) {
                g.fillRect(0, 0, 1, 1);
            }
            if (base) {
                g.setColor(new Color(0x535341));
                g.setComposite(AlphaComposite.SrcOver.derive(.8f));
                g.fillRect(0, 0, 1, 1);
            }
        } finally {
            g.dispose();
        }
        return image.getRGB(0, 0);
    }
}
