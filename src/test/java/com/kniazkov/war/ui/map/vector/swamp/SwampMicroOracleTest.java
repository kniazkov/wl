package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Исходные 11 760 испытаний, четыре цвета и точная граница следующей фазы. */
final class SwampMicroOracleTest {
    private static final long FINGERPRINT = 0x123456789abcdef0L;

    @Test
    void allSourceAndIndependentOwnerStreamsMatchPinnedJavascript() throws IOException, NoSuchAlgorithmException {
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            var seq = SwampReference.sequence(mode);
            var generator = new SwampMicroGenerator(seq.field());
            actual.add(trace(new Header("source", mode, "-", "-"), generator, seq.cells(), seq.random()));
            var cells = seq.cells();
            for (var owner : List.of(cells.get(0), cells.get(cells.size() / 2), cells.get(cells.size() - 1))) {
                var random = SwampMicroGenerator.ownerRandom(FINGERPRINT, owner);
                actual.add(trace(new Header("owner", mode, owner.x() + "," + owner.y(), Long.toString(random.state())),
                        generator, List.of(owner), random));
            }
        }
        assertEquals(12, actual.size());
        assertEquals(SwampReference.lines("micro.tsv"), actual);
    }

    @Test
    void allRealWorldOwnersMatchIndependentSeededJavascript() throws IOException, NoSuchAlgorithmException {
        var actual = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            var geography = SwampReference.geography(mode);
            var swamp = new SwampLandscape(geography, new RiverLandscape(geography));
            var generator = new SwampMicroGenerator(swamp.region(SwampReference.PLAN));
            for (var owner : SwampReference.cells(mode)) {
                var random = SwampMicroGenerator.ownerRandom(geography.fingerprint(), owner);
                var header = new Header("world", mode, owner.x() + "," + owner.y(), Long.toString(random.state()));
                actual.add(trace(header, generator, List.of(owner), random));
            }
        }
        assertEquals(56, actual.size());
        assertEquals(SwampReference.lines("micro-world.tsv"), actual);
    }

    @Test
    void fourSourceBandsKeepPaletteOpacityAndOrder() throws IOException {
        var hex = HexFormat.of();
        var actual = Arrays.stream(SwampMicroBand.values()).map(band ->
                hex.toHexDigits(band.color().getRGB() & 0xffffff, 6) + "\t"
                        + hex.toHexDigits(Float.floatToRawIntBits(band.opacity()))).toList();
        assertEquals(SwampReference.lines("micro-palette.tsv"), actual);
    }

    private static String trace(Header header, SwampMicroGenerator generator,
                                List<Cell> cells, SwampRandom random) throws NoSuchAlgorithmException {
        var results = new Trace();
        for (var cell : cells) {
            results.cell(generator, cell, random);
        }
        return header.kind() + "\t" + header.mode() + "\t" + header.owner() + "\t" + header.seed()
                + "\t" + results.summary(random.state());
    }

    private record Header(String kind, int mode, String owner, String seed) {
    }

    private static String hash(List<String> rows) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(String.join("\n", rows).getBytes(StandardCharsets.UTF_8)));
    }

    private static final class Trace {
        private final List<String> states = new ArrayList<>();
        private final EnumMap<SwampMicroBand, List<String>> bands = new EnumMap<>(SwampMicroBand.class);

        Trace() {
            for (var band : SwampMicroBand.values()) {
                bands.put(band, new ArrayList<>());
            }
        }

        void cell(SwampMicroGenerator generator, Cell cell, SwampRandom random) {
            for (int t = 0; t < SwampMicroGenerator.TRIALS; t++) {
                generator.trial(cell, t, random, mark -> bands.get(mark.band()).add(Arrays.stream(mark.coordinates())
                        .mapToObj(Integer::toString).collect(Collectors.joining(","))));
                states.add(cell.x() + "," + cell.y() + "," + t + "," + random.state());
            }
        }

        String summary(long end) throws NoSuchAlgorithmException {
            var result = new ArrayList<String>();
            result.add(Integer.toString(states.size()));
            result.add(hash(states));
            result.add(Long.toString(end));
            for (var band : SwampMicroBand.values()) {
                var marks = bands.get(band);
                result.add(Integer.toString(marks.size()));
                result.add(hash(marks));
            }
            return String.join("\t", result);
        }
    }
}
