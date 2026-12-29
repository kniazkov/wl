package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShoreNoise;
import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Независимый oracle извлекает два исходных JS цикла вместе с последним расходом RNG. */
final class RiverBankOracleTest {
    @Test
    void exactOriginalTrialsAndEveryRelativeCoordinateIncludingStoneBoundary() throws Exception {
        try (var input = getClass().getResourceAsStream("/river/bank-oracle.tsv")) {
            assertNotNull(input);
            for (String line : new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                var columns = line.split("\t");
                int mode = Integer.parseInt(columns[0]);
                var result = generate(new Table(mode), 72, 64, columns[1]);
                assertEquals(line, digest(mode, columns[1], result));
            }
        }
    }

    static Result generate(RiverBankSamples source, int width, int height, String seeds) {
        var seed = Arrays.stream(seeds.split(",")).mapToLong(Long::parseLong).toArray();
        var random = new WaveRandom((int) seed[0]);
        var generator = new RiverBankStrata(source);
        var marks = new ArrayList<RiverBankMark>();
        for (int x = 0; x < width - 8; x++) {
            for (int y = 0; y < height - 8; y++) {
                generator.trial(x, y, random, marks::add);
            }
        }
        assertEquals(new WaveRandom((int) seed[1]).next(), random.next(), "Граница первого flush");
        random = new WaveRandom((int) seed[1]);
        var micro = new RiverBankMicro(source);
        int stones = 0;
        for (int y = 0; y < height - 8; y++) {
            for (int x = 0; x < width - 8; x++) {
                if (micro.trial(x, y, random, marks::add)) {
                    stones++;
                }
            }
        }
        assertEquals(new WaveRandom((int) seed[2]).next(), random.next(), "Граница второго flush");
        return new Result(marks, stones);
    }

    static String digest(int mode, String seeds, Result result) throws Exception {
        var groups = new LinkedHashMap<String, Integer>();
        var rows = new ArrayList<String>();
        for (var mark : result.marks()) {
            var band = mark.band();
            String key = "%d:%06x:%08x".formatted(band.phase(), band.color().getRGB() & 0xffffff,
                    Float.floatToIntBits(band.opacity()));
            groups.merge(key, 1, Integer::sum);
            rows.add(key.replace(':', '\t') + "\t" + mark.kind() + "\t"
                    + Arrays.stream(mark.coordinates()).mapToObj(Integer::toString).collect(Collectors.joining(",")));
        }
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8)));
        String counts = groups.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining(","));
        return String.join("\t", Integer.toString(mode), seeds, Integer.toString(rows.size()),
                Integer.toString(result.stones()), counts, hash);
    }

    /** Компактная исходная таблица ровно в тех же Float32 значениях, что у JS. */
    private static final class Table implements RiverBankSamples {
        private final int mode;
        private final ShoreNoise noise;

        Table(int mode) {
            this.mode = mode;
            noise = new ShoreNoise(84615 + 375 * mode);
        }

        @Override
        public float distance(int x, int y) {
            int u = x + 4;
            int v = y + 4;
            return u + 72 * v >= 72 * 64 ? Float.NaN
                    : u % 13 < 6 ? -2 - v % 5 : (u + 3 * v + mode * 7) % 40 - 15;
        }

        @Override
        public float inland(int x, int y) {
            return ((x + 4) * 7 + (y + 4) * 5 + mode) % 11 / 10f;
        }

        @Override
        public float hill(int x, int y) {
            return (x + 4 + mode * 2) % 11 / 10f;
        }

        @Override
        public float stone(int x, int y) {
            return ((y + 4) * 3 + x + 4) % 13 / 12f;
        }

        @Override
        public float wood(int x, int y) {
            return ((x + 4) * 3 + (y + 4) * 2 + mode) % 11 / 10f;
        }

        @Override
        public float bank(int x, int y) {
            return (float) (.13 + ((x + 4 + 2 * (y + 4) + mode) % 5) * .028);
        }

        @Override
        public double noise(double x, double y) {
            return noise.at(x, y);
        }
    }

    record Result(List<RiverBankMark> marks, int stones) {
    }
}
