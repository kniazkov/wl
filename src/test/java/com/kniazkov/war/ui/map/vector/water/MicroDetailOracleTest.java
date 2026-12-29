package com.kniazkov.war.ui.map.vector.water;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимый JS oracle именно второго цикла после исходных волн и слоёв земли. */
class MicroDetailOracleTest {
    @Test
    void originalAllCompoundShapesPalettesStoneTrialsAndNextRandomMatchJavascript()
            throws IOException, NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/water/micro.tsv"))) {
            expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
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
        var marks = new ArrayList<MicroDetailMark>();
        var generator = new MicroDetailGenerator(input.samples(), line.noise(), marks::add);
        int stones = 0;
        for (int y = 0; y <= 360; y++) {
            for (int x = 0; x <= 576; x++) {
                if (generator.trial(x, y, random)) {
                    stones++;
                }
            }
        }
        return new Original(List.copyOf(marks), stones, Math.round(random.next() * 4294967296.0));
    }

    private static String digest(int mode, Original original) throws NoSuchAlgorithmException {
        var rows = new ArrayList<String>();
        var counts = new LinkedHashMap<MicroDetailBand, Integer>();
        for (var mark : original.marks()) {
            counts.merge(mark.band(), 1, Integer::sum);
            rows.add(mode + "\t" + rgb(mark.band()) + "\t" + alpha(mark.band()) + "\t" + shape(mark));
        }
        String order = counts.entrySet().stream()
                .map(entry -> rgb(entry.getKey()) + " " + alpha(entry.getKey()) + ":" + entry.getValue())
                .collect(Collectors.joining(","));
        var hash = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        return mode + "\t" + rows.size() + "\t" + order + "\t" + original.stones()
                + "\t" + original.next() + "\t" + HexFormat.of().formatHex(hash);
    }

    private static String rgb(MicroDetailBand band) {
        return HexFormat.of().toHexDigits(band.color().getRGB() & 0xffffff, 6);
    }

    private static String alpha(MicroDetailBand band) {
        return HexFormat.of().toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static String pair(BankPolygon.Point point) {
        return point.x() + "," + point.y();
    }

    private static String shape(MicroDetailMark mark) {
        return pair(mark.start()) + "," + pair(mark.a()) + "," + pair(mark.b())
                + (mark.kind() == MicroDetailMark.Kind.TRIANGLE ? "" : "," + pair(mark.c()))
                + (mark.kind() == MicroDetailMark.Kind.POLYGON ? "," + pair(mark.d()) : "");
    }

    record Original(List<MicroDetailMark> marks, int stones, long next) {
    }
}
