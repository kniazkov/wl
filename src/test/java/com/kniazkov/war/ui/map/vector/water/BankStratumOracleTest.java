package com.kniazkov.war.ui.map.vector.water;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимый исходный JS oracle после таблицы шума, ряби и групп бликов. */
class BankStratumOracleTest {
    @Test
    void allOriginalPolygonsPaletteOwnerOrderAndNextRandomMatchPinnedJavascript()
            throws IOException, NoSuchAlgorithmException {
        List<String> expected;
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/water/strata.tsv"))) {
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
        var input = new RawInput(line);
        var result = new ArrayList<BankStratum>();
        var random = afterStrata(mode, line, input, result::add);
        return new Original(List.copyOf(result), Math.round(random.next() * 4294967296.0));
    }

    static WaveRandom afterStrata(int mode, Shoreline line, RawInput input, Consumer<BankStratum> receiver) {
        var random = afterWaves(mode, line, input);
        var generator = new BankStratumGenerator(input::bank, input.base::hill, input::distance, line.noise());
        // Макет включает крайний узел 576/360 (в отличие от игровых владельцев).
        for (int x = 0; x <= 576; x++) {
            for (int y = 0; y <= 360; y++) {
                var stratum = generator.trial(x, y, random);
                if (stratum != null) {
                    receiver.accept(stratum);
                }
            }
        }
        return random;
    }

    private static WaveRandom afterWaves(int mode, Shoreline line, RawInput input) {
        var random = new WaveRandom(84615 + 375 * mode);
        var generator = new WaveGenerator(line.noise(), (x, y) -> input.distance(
                Math.clamp((int) Math.round(x), -3, 579), Math.clamp((int) Math.round(y), -3, 363)),
                mark -> { });
        for (int i = 0; i < 65536; i++) {
            random.next();
        }
        for (int i = 0; i < 8300; i++) {
            generator.crest(random.next() * 576, random.next() * 360, random);
        }
        for (int i = 0; i < 450; i++) {
            generator.cluster(random.next() * 576, random.next() * 360, random);
        }
        return random;
    }

    private static String digest(int mode, Original original) throws NoSuchAlgorithmException {
        var rows = new ArrayList<String>();
        for (var stratum : original.strata()) {
            for (var band : BankStratumBand.values()) {
                rows.add(mode + "\t" + rgb(band) + "\t" + alpha(band) + "\t" + shape(stratum.polygon(band)));
            }
        }
        String counts = java.util.Arrays.stream(BankStratumBand.values())
                .filter(band -> !original.strata().isEmpty())
                .map(band -> rgb(band) + " " + alpha(band) + ":" + original.strata().size())
                .collect(Collectors.joining(","));
        var hash = MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        return mode + "\t" + rows.size() + "\t" + counts + "\t" + original.next()
                + "\t" + HexFormat.of().formatHex(hash);
    }

    private static String rgb(BankStratumBand band) {
        return HexFormat.of().toHexDigits(band.color().getRGB() & 0xffffff, 6);
    }

    private static String alpha(BankStratumBand band) {
        return HexFormat.of().toHexDigits(Float.floatToRawIntBits(band.opacity()));
    }

    private static String shape(BankPolygon polygon) {
        return polygon.x() + "," + polygon.y() + "," + polygon.ax() + "," + polygon.ay()
                + "," + polygon.bx() + "," + polygon.by()
                + (polygon.triangle() ? "" : "," + polygon.cx() + "," + polygon.cy());
    }

    static final class RawInput {
        private final ShorePlan plan = new ShorePlan(-3, -3, 580, 364);
        private final float[] distance = new float[plan.width() * plan.height()];
        private final float[] bank = new float[plan.width() * plan.height()];
        private final ShoreBaseField base;

        RawInput(Shoreline line) {
            var materials = line.materials(plan);
            base = materials.shore().base();
            for (int y = plan.top(); y < plan.bottom(); y++) {
                for (int x = plan.left(); x < plan.right(); x++) {
                    double original = line.original(base, x, y);
                    int index = plan.index(x, y);
                    distance[index] = (float) original;
                    bank[index] = materials.value(ShoreMaterial.BANK, x, y, original);
                }
            }
        }

        MicroDetailSamples samples() {
            return new MicroDetailSamples(this::distance, this::bank, base::hill, base::stone, base::wood);
        }

        float distance(int x, int y) {
            // Внешняя guard-строка в исходном JS нулевая; за ней сравнение
            // с undefined тоже останавливает поиск глубины.
            return y >= plan.bottom() ? 0 : distance[plan.index(x, y)];
        }

        float bank(int x, int y) {
            return y >= plan.bottom() ? 0 : bank[plan.index(x, y)];
        }
    }

    record Original(List<BankStratum> strata, long next) {
    }
}
