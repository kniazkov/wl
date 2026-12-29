package com.kniazkov.war.ui.map.vector.water;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимый JS: полный исходный поток, глобальная сортировка и следующий LCG. */
class StoneOracleTest {
    @Test
    void allThreeOriginalSortedStonesAndFacesMatchJavascript() throws IOException, NoSuchAlgorithmException {
        List<String> expected;
        try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/water/stone.tsv"))) {
            expected = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            var line = new Shoreline(ShoreOracleFixtures.cases().get(mode).source(), 84615 + 375 * mode);
            actual.add(digest(mode, original(mode, line)));
        }
        assertEquals(expected, actual);
    }

    static Original original(int mode, Shoreline line) {
        var input = new BankStratumOracleTest.RawInput(line);
        var random = BankStratumOracleTest.afterStrata(mode, line, input, stratum -> { });
        var stones = new ArrayList<StoneCandidate>();
        var generator = new MicroDetailGenerator(input.samples(), line.noise(), mark -> { }, stones::add);
        for (int y = 0; y <= 360; y++) {
            for (int x = 0; x <= 576; x++) {
                generator.trial(x, y, random);
            }
        }
        stones.sort(Comparator.comparingDouble(StoneCandidate::y));
        var shapes = stones.stream().map(stone -> StoneShape.of(stone, random)).toList();
        return new Original(shapes, Math.round(random.next() * 4294967296.0));
    }

    private static String digest(int mode, Original original) throws NoSuchAlgorithmException {
        var rows = new ArrayList<String>();
        for (var shape : original.shapes()) {
            var stone = shape.candidate();
            rows.add(stone.column() + "," + stone.row() + "," + scaled(stone.x()) + "," + scaled(stone.y())
                    + "," + scaled(stone.radius()) + "," + scaled(stone.distance()));
        }
        for (var shape : original.shapes()) {
            for (var face : shape.faces()) {
                rows.add(HexFormat.of().toHexDigits(face.color().getRGB() & 0xffffff, 6) + "\t"
                        + HexFormat.of().toHexDigits(Float.floatToRawIntBits(face.opacity())) + "\t"
                        + (face.arc() ? "Q" : "L") + "\t" + face.points().stream()
                        .map(point -> point.x() + "," + point.y()).collect(Collectors.joining(",")));
            }
        }
        var bytes = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        return mode + "\t" + original.shapes().size() + "\t" + (rows.size() - original.shapes().size())
                + "\t" + original.next() + "\t" + HexFormat.of().formatHex(bytes);
    }

    private static long scaled(double value) {
        return Math.round(value * 1e8);
    }

    record Original(List<StoneShape> shapes, long next) {
    }
}
