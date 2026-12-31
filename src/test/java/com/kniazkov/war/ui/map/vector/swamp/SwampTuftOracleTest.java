package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.geom.PathIterator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Последовательный RNG и геометрия эталонных 817 кустов, без подмены региональным RNG. */
final class SwampTuftOracleTest {
    @Test
    void originalStandPositionsAllShapesAndSeedsMatchJavascript() throws IOException, NoSuchAlgorithmException {
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            actual.add(row(mode));
        }
        assertEquals(SwampReference.lines("tuft.tsv"), actual);
    }

    private static String row(int mode) throws IOException, NoSuchAlgorithmException {
        var seq = SwampReference.sequence(mode);
        var micro = new SwampMicroGenerator(seq.field());
        for (var cell : seq.cells()) {
            micro.cell(cell, seq.random(), mark -> { });
        }
        long boundary = seq.random().state();
        var noise = new SwampNoise(new SwampRandom(2893 + mode * 7821));
        var generator = new SwampTuftCandidates(seq.field(), shore(mode), noise, 576, 360, false);
        var stands = new ArrayList<SwampTuft>();
        Consumer<SwampTuft> greedy = candidate -> {
            if (stands.stream().noneMatch(candidate::overlaps)) {
                stands.add(candidate);
            }
        };
        for (var cell : seq.cells()) {
            generator.cell(cell, seq.random(), greedy);
        }
        for (int y = 3; y < 360; y += 2) {
            for (int x = 1; x < 576; x += 2) {
                generator.edge(x, y, seq.random(), greedy);
            }
        }
        long placement = seq.random().state();
        stands.sort(Comparator.comparingDouble(SwampTuft::y));
        var positions = stands.stream().map(SwampTuftOracleTest::stand).toList();
        var shadows = new ArrayList<String>();
        var plants = new ArrayList<String>();
        for (var tuft : stands) {
            var shapes = new SwampTuftGeometry(tuft, seq.random()).build();
            shapes.shadows().stream().map(SwampTuftOracleTest::shape).forEach(shadows::add);
            shapes.plants().stream().map(SwampTuftOracleTest::shape).forEach(plants::add);
        }
        return mode + "\t" + boundary + "\t" + placement + "\t" + seq.random().state() + "\t" + stands.size()
                + "\t" + hash(positions) + "\t" + shadows.size() + "\t" + hash(shadows) + "\t" + plants.size()
                + "\t" + hash(plants) + "\t" + stands.stream().mapToInt(SwampTuft::heads).sum();
    }

    static DoubleBinaryOperator shore(int mode) throws IOException {
        var values = new float[SwampReference.PLAN.width() * SwampReference.PLAN.height()];
        try (var raw = Objects.requireNonNull(SwampReference.class.getResourceAsStream(
                "/swamp/tuft-shore-" + mode + ".f32.gz.b64"))) {
            var packed = Base64.getMimeDecoder().decode(raw.readAllBytes());
            try (var input = new GZIPInputStream(new ByteArrayInputStream(packed))) {
                ByteBuffer.wrap(input.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(values);
            }
        }
        return (x, y) -> {
            float value = values[(Math.toIntExact(Math.round(y)) + 4) * 585 + Math.toIntExact(Math.round(x)) + 4];
            assertTrue(Float.isFinite(value), () -> "Неожиданный отсчёт " + x + ", " + y);
            return value;
        };
    }

    static String stand(SwampTuft tuft) {
        var hex = HexFormat.of();
        return hex.toHexDigits(Double.doubleToRawLongBits(tuft.x())) + ","
                + hex.toHexDigits(Double.doubleToRawLongBits(tuft.y())) + ","
                + hex.toHexDigits(Double.doubleToRawLongBits(tuft.scale())) + "," + tuft.heads();
    }

    static String shape(SwampTuftShape shape) {
        var points = new ArrayList<String>();
        var coords = new double[6];
        for (var it = shape.path().getPathIterator(null); !it.isDone(); it.next()) {
            int kind = it.currentSegment(coords);
            var row = new StringBuilder(command(kind));
            int count = kind == PathIterator.SEG_QUADTO ? 4 : kind == PathIterator.SEG_CLOSE ? 0 : 2;
            for (int i = 0; i < count; i++) {
                row.append(',').append(Math.round(coords[i] * 10));
            }
            points.add(row.toString());
        }
        return HexFormat.of().toHexDigits(shape.rgb(), 6) + "|" + Math.round(shape.opacity() * 100) + "|"
                + Math.round(shape.width() * 10) + "|" + String.join(";", points);
    }

    private static String command(int kind) {
        return switch (kind) {
            case PathIterator.SEG_MOVETO -> "M";
            case PathIterator.SEG_LINETO -> "L";
            case PathIterator.SEG_QUADTO -> "Q";
            case PathIterator.SEG_CLOSE -> "Z";
            default -> throw new IllegalStateException();
        };
    }

    static String hash(List<String> rows) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8)));
    }
}
