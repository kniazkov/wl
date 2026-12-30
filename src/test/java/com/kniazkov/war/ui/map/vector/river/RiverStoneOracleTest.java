package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Точный независимый oracle исходного sorted stone/wake цикла и обеих границ прежнего #335. */
final class RiverStoneOracleTest {
    @Test
    void originalSortedRngAndEveryFacetAndWakeAreExact() throws Exception {
        try (var input = getClass().getResourceAsStream("/river/stone-oracle.tsv")) {
            assertNotNull(input);
            for (String line : new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                var columns = line.split("\t");
                int mode = Integer.parseInt(columns[0]);
                var source = new Table(mode);
                var shapes = generate(source, 72, 64, columns[1]);
                assertEquals(line, digest(mode, columns[1], shapes));
            }
        }
    }

    static List<RiverStoneShape> generate(Source source, int width, int height, String seeds) {
        var seed = Arrays.stream(seeds.split(",")).mapToLong(Long::parseLong).toArray();
        var random = new WaveRandom((int) seed[0]);
        var strata = new RiverBankStrata(source);
        for (int x = 0; x < width - 8; x++) {
            for (int y = 0; y < height - 8; y++) {
                strata.trial(x, y, random, mark -> { });
            }
        }
        assertEquals(new WaveRandom((int) seed[1]).next(), random.next(), "Граница первого flush");
        random = new WaveRandom((int) seed[1]);
        var candidates = new ArrayList<RiverStoneCandidate>();
        var micro = new RiverBankMicro(source, candidates::add);
        for (int y = 0; y < height - 8; y++) {
            for (int x = 0; x < width - 8; x++) {
                micro.trial(x, y, random, mark -> { });
            }
        }
        assertEquals(new WaveRandom((int) seed[2]).next(), random.next(), "Граница камней");
        random = new WaveRandom((int) seed[2]);
        candidates.sort(Comparator.comparingDouble(RiverStoneCandidate::y));
        var shapes = new ArrayList<RiverStoneShape>();
        for (var stone : candidates) {
            shapes.add(RiverStoneShape.of(stone, random, source.river(stone), source.direction(stone)));
        }
        assertEquals(new WaveRandom((int) seed[3]).next(), random.next(), "Последнее состояние RNG");
        return shapes;
    }

    static String digest(int mode, String seeds, List<RiverStoneShape> shapes) throws Exception {
        var rows = rows(shapes);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8)));
        long layers = rows.stream().filter(s -> s.startsWith("face\t")).count();
        long wakes = rows.stream().filter(s -> s.startsWith("wake\t")).count();
        return String.join("\t", Integer.toString(mode), seeds, Integer.toString(shapes.size()),
                Long.toString(layers), Long.toString(wakes), hash);
    }

    static List<String> rows(List<RiverStoneShape> shapes) {
        var rows = new ArrayList<String>();
        for (var shape : shapes) {
            var s = shape.candidate();
            rows.add("stone\t%d,%d,%d,%d,%d,%08x".formatted(s.column(), s.row(), Math.round(s.x() * 1e6),
                    Math.round(s.y() * 1e6), Math.round(s.radius() * 1e6), Float.floatToIntBits((float) s.distance())));
            boolean wake = false;
            for (var layer : shape.layers()) {
                if (layer.local() && !wake) {
                    var w = shape.wake();
                    rows.add("wake\t" + numbers(w.x(), w.y(), w.angle(), w.scale()));
                    wake = true;
                }
                rows.add("face\t%06x\t%08x\t%s\t%s\t%s".formatted(layer.color().getRGB() & 0xffffff,
                        Float.floatToIntBits(layer.opacity()), layer.local() ? "local" : "world",
                        layer.kind(), numbers(layer.coordinates())));
            }
        }
        return rows;
    }

    private static String numbers(double... coordinates) {
        return Arrays.stream(coordinates).mapToLong(v -> Math.round(v * 100)).mapToObj(Long::toString)
                .collect(Collectors.joining(","));
    }

    /** Исходные поля, география и угол каждой независимой пробы. */
    interface Source extends RiverBankSamples {
        boolean river(RiverStoneCandidate stone);

        double direction(RiverStoneCandidate stone);
    }

    private static final class Table implements Source {
        private final int mode;
        private final RiverBankOracleTest.Table samples;

        Table(int mode) {
            this.mode = mode;
            samples = new RiverBankOracleTest.Table(mode);
        }

        @Override
        public float distance(int x, int y) {
            return samples.distance(x, y);
        }

        @Override
        public float inland(int x, int y) {
            return samples.inland(x, y);
        }

        @Override
        public float hill(int x, int y) {
            return samples.hill(x, y);
        }

        @Override
        public float stone(int x, int y) {
            return samples.stone(x, y);
        }

        @Override
        public float wood(int x, int y) {
            return samples.wood(x, y);
        }

        @Override
        public float bank(int x, int y) {
            return samples.bank(x, y);
        }

        @Override
        public double noise(double x, double y) {
            return samples.noise(x, y);
        }

        @Override
        public boolean river(RiverStoneCandidate stone) {
            int x = (int) Math.floor(stone.x() / 36);
            int y = (int) Math.floor(stone.y() / 36);
            return (x + y + mode) % 2 == 0;
        }

        @Override
        public double direction(RiverStoneCandidate stone) {
            int x = Math.toIntExact(Math.round(stone.x())) + 4;
            int y = Math.toIntExact(Math.round(stone.y())) + 4;
            return (float) (((x * 11 + y * 7 + mode * 3) % 63 - 31) * .1);
        }
    }
}
