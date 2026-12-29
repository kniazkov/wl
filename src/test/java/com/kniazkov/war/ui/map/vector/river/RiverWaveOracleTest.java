package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShoreNoise;
import com.kniazkov.war.ui.map.vector.water.WaveBand;
import com.kniazkov.war.ui.map.vector.water.WaveMark;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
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

/** Независимый pinned JavaScript oracle всей последовательности и поворота исходных гребней. */
final class RiverWaveOracleTest {
    @Test
    void exactOriginalShapeSequenceAndPaletteOnThreeSyntheticFields() throws Exception {
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            final int scene = mode;
            actual.add(digest(mode, original(mode, (x, y) -> synthetic(scene, x, y))));
        }
        assertEquals(read("/river/waves.tsv"), actual);
    }

    private static RiverWavePoint synthetic(int mode, double x, double y) {
        int u = Math.clamp((int) Math.round(x) + 4, 1, 583);
        int v = Math.clamp((int) Math.round(y) + 4, 1, 367);
        float distance = ((u * 17 + v * 29 + u * v * 3 + mode * 19) % 61) / 2f - 8;
        float inland = (float) (((u * 3 + v * 7 + mode) % 11) / 10.0);
        return new RiverWavePoint(distance, inland, 1, 0, false);
    }

    @Test
    void exactIndependentTangentRotationOf240QuantizedMarks() throws IOException {
        for (var line : read("/river/wave-tangent.tsv")) {
            String[] row = line.split("\t");
            var mark = WaveMark.of(WaveBand.GLINT, number(row, 0), number(row, 1),
                    number(row, 6), number(row, 7), number(row, 8));
            var axis = RiverWaveAxis.of(number(row, 2), number(row, 3),
                    new RiverWavePoint(8, 1, number(row, 4), number(row, 5), true), false);
            var result = RiverWaveMark.of(mark, axis);
            assertEquals(row[9], absolute(result));
        }
    }

    private static double number(String[] row, int index) {
        return Double.parseDouble(row[index]);
    }

    private static String absolute(RiverWaveMark m) {
        return m.x() + "," + m.y() + "," + m.qx() + "," + m.qy() + "," + m.dx() + "," + m.dy()
                + "," + m.lx() + "," + m.ly();
    }

    static List<RiverWaveMark> original(int mode, RiverWaveGenerator.Source source) {
        int seed = 84615 + 375 * mode;
        var marks = new ArrayList<RiverWaveMark>();
        var noise = new ShoreNoise(seed);
        var generator = new RiverWaveGenerator(noise::at, source, marks::add, true);
        var random = new WaveRandom(seed);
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

    static String digest(int mode, List<RiverWaveMark> marks) throws NoSuchAlgorithmException {
        var counts = new LinkedHashMap<WaveBand, Integer>();
        var rows = new ArrayList<String>();
        for (var mark : marks) {
            counts.merge(mark.band(), 1, Integer::sum);
            rows.add(mode + "\t" + rgb(mark.band()) + "\t" + alpha(mark.band()) + "\t" + relative(mark));
        }
        String order = counts.entrySet().stream()
                .map(e -> rgb(e.getKey()) + " " + alpha(e.getKey()) + ":" + e.getValue())
                .collect(Collectors.joining(","));
        var hash = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        return mode + "\t" + marks.size() + "\t" + order + "\t" + HexFormat.of().formatHex(hash);
    }

    private static String relative(RiverWaveMark m) {
        return m.x() + "," + m.y() + "," + (m.qx() - m.x()) + "," + (m.qy() - m.y()) + ","
                + (m.dx() - m.x()) + "," + (m.dy() - m.y()) + "," + (m.lx() - m.dx()) + "," + (m.ly() - m.dy());
    }

    private static String rgb(WaveBand band) {
        return HexFormat.of().toHexDigits(band.color().getRGB() & 0xffffff, 6);
    }

    private static String alpha(WaveBand band) {
        return HexFormat.of().toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static List<String> read(String resource) throws IOException {
        try (var input = Objects.requireNonNull(RiverWaveOracleTest.class.getResourceAsStream(resource))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }
}
