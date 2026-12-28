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

/** Оригинальная последовательность SVG испытаний и все относительные координаты независимо от мировых владельцев. */
class WaveOracleTest {
    @Test
    void originalThreeScenesMatchAllOrderedShapesPaletteAndCountsExactly() throws IOException,
            NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/water/waves.tsv"))) {
            expected = new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            actual.add(digest(mode, original(mode)));
        }
        assertEquals(expected, actual);
    }

    static List<WaveMark> original(int mode) {
        int seed = 84615 + 375 * mode;
        var line = new Shoreline(ShoreOracleFixtures.cases().get(mode).source(), seed);
        var raw = new ShorePlan(-3, -3, 580, 364);
        var field = line.sample(raw);
        var values = new float[raw.width() * raw.height()];
        for (int y = raw.top(); y < raw.bottom(); y++) {
            for (int x = raw.left(); x < raw.right(); x++) {
                values[raw.index(x, y)] = (float) line.original(field.base(), x, y);
            }
        }
        var marks = new ArrayList<WaveMark>();
        var generator = new WaveGenerator(line.noise(), (x, y) -> values[raw.index(
                Math.clamp((int) Math.round(x), -3, 579), Math.clamp((int) Math.round(y), -3, 363))], marks::add);
        var random = new WaveRandom(seed);
        // Та же начальная таблица оригинала уже потребила 65536 значений.
        for (int i = 0; i < 65536; i++) {
            random.next();
        }
        for (int i = 0; i < 8300; i++) {
            generator.crest(random.next() * 576, random.next() * 360, random);
        }
        for (int i = 0; i < 450; i++) {
            generator.cluster(random.next() * 576, random.next() * 360, random);
        }
        return List.copyOf(marks);
    }

    private static String digest(int mode, List<WaveMark> marks) throws NoSuchAlgorithmException {
        var counts = new LinkedHashMap<WaveBand, Integer>();
        var rows = new ArrayList<String>();
        for (var mark : marks) {
            counts.merge(mark.band(), 1, Integer::sum);
            rows.add(mode + "\t" + rgb(mark.band()) + "\t" + alpha(mark.band()) + "\t" + shape(mark));
        }
        String order = counts.entrySet().stream()
                .map(e -> rgb(e.getKey()) + " " + alpha(e.getKey()) + ":" + e.getValue())
                .collect(Collectors.joining(","));
        var hash = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        return mode + "\t" + marks.size() + "\t" + order + "\t" + HexFormat.of().formatHex(hash);
    }

    private static String rgb(WaveBand band) {
        return HexFormat.of().toHexDigits(band.color().getRGB() & 0xffffff, 6);
    }

    private static String alpha(WaveBand band) {
        return HexFormat.of().toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static String shape(WaveMark m) {
        return m.x() + "," + m.y() + "," + m.qx() + "," + m.qy() + "," + m.dx() + "," + m.dy()
                + "," + m.lx() + "," + m.ly();
    }
}
