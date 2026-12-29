package com.kniazkov.war.ui.map.vector.river;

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

/** Независимый pinned оригинал продольных штрихов: последовательность, цвет и координаты. */
final class RiverStreakOracleTest {
    @Test
    void originalLoopMatchesThreeSyntheticCoursesAndThresholdFields() throws Exception {
        var actual = new ArrayList<String>();
        var courses = readCourses(read("/river/streak-line.tsv"));
        for (int mode = 0; mode < courses.size(); mode++) {
            final int scene = mode;
            var course = courses.get(mode);
            actual.add(digest(mode, course, original(course, (x, y) -> synthetic(scene, x, y))));
        }
        assertEquals(read("/river/streaks.tsv"), actual);
    }

    private static RiverStreakSample synthetic(int mode, double x, double y) {
        int u = (int) Math.round(x) + 4;
        int v = (int) Math.round(y) + 4;
        float distance = ((u * 17 + v * 29 + u * v * 3 + mode * 19) % 43) / 2f - 1;
        float inland = (float) (((u * 3 + v * 7 + mode) % 11) / 10.0);
        float hill = (float) (((u * 5 + v * 7 + mode * 2) % 11) / 10.0);
        float stone = (float) (((u * 11 + v * 3 + mode * 7) % 13) / 12.0);
        return new RiverStreakSample(distance, inland, hill, stone);
    }

    static List<OriginalCourse> readCourses(List<String> lines) {
        var groups = new LinkedHashMap<Integer, List<Node>>();
        var seeds = new LinkedHashMap<Integer, Integer>();
        for (var line : lines) {
            var row = line.split("\t");
            int mode = Integer.parseInt(row[0]);
            seeds.putIfAbsent(mode, (int) Long.parseLong(row[1]));
            groups.computeIfAbsent(mode, ignored -> new ArrayList<>()).add(new Node(Double.parseDouble(row[2]),
                    Double.parseDouble(row[3]), Double.parseDouble(row[4]), Double.parseDouble(row[5])));
        }
        return groups.entrySet().stream().map(e -> new OriginalCourse(seeds.get(e.getKey()),
                List.copyOf(e.getValue()))).toList();
    }

    static List<RiverStreakMark> original(OriginalCourse course, RiverStreakGenerator.Source source) {
        var marks = new ArrayList<RiverStreakMark>();
        var random = new WaveRandom(course.seed());
        var generator = new RiverStreakGenerator(shape -> source, marks::add);
        for (int i = 0; i < course.size() * .65; i++) {
            generator.trial(course, random);
        }
        return List.copyOf(marks);
    }

    static String digest(int mode, OriginalCourse course, List<RiverStreakMark> marks) throws NoSuchAlgorithmException {
        var counts = new LinkedHashMap<RiverStreakBand, Integer>();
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
        return mode + "\t" + (int) Math.ceil(course.size() * .65) + "\t" + marks.size() + "\t" + order
                + "\t" + HexFormat.of().formatHex(hash);
    }

    private static String shape(RiverStreakMark m) {
        return m.x() + "," + m.y() + "," + m.qx() + "," + m.qy() + "," + m.ex() + "," + m.ey()
                + "," + m.bx() + "," + m.by();
    }

    private static String rgb(RiverStreakBand band) {
        return HexFormat.of().toHexDigits(band.color().getRGB() & 0xffffff, 6);
    }

    private static String alpha(RiverStreakBand band) {
        return HexFormat.of().toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static List<String> read(String resource) throws IOException {
        try (var input = Objects.requireNonNull(RiverStreakOracleTest.class.getResourceAsStream(resource))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    record OriginalCourse(int seed, List<Node> nodes) implements RiverStreakCourse {
        @Override
        public int size() {
            return nodes.size();
        }

        @Override
        public Walk start(int index) {
            return steps -> {
                int i = Math.min(index + steps, nodes.size() - 2);
                var q = nodes.get(i);
                var r = nodes.get(i + 1);
                double d = r.length() - q.length();
                return new RiverStreakPoint(q.x(), q.y(), q.radius(), (r.x() - q.x()) / d, (r.y() - q.y()) / d);
            };
        }
    }

    record Node(double x, double y, double radius, double length) {
    }
}
