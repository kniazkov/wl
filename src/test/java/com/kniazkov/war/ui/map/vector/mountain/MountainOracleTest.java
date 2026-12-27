package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.List;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Сравнивает точные формулы Java с оригинальным последовательным LCG только на фиксированных сценах. */
class MountainOracleTest {
    @Test
    void originalPinnedParametersMatchAllFourScenes() throws NoSuchAlgorithmException {
        for (var fixture : MountainOracleFixtures.cases()) {
            var cones = originalSequence(fixture);
            assertEquals(fixture.count(), cones.size());
            var bytes = ByteBuffer.allocate(cones.size() * 5 * Long.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            for (var cone : cones) {
                put(bytes, cone.x(), cone.y(), cone.height(), cone.radius(), cone.angle());
            }
            var digest = MessageDigest.getInstance("SHA-256").digest(bytes.array());
            assertEquals(fixture.digest(), HexFormat.of().formatHex(digest));
        }
    }

    static List<MountainCone> originalSequence(MountainOracleFixtures.Fixture fixture) {
        var random = new OriginalRandom();
        var peaks = new MountainPeak[10][16];
        var cones = new ArrayList<MountainCone>();
        int road = 0;
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                if (fixture.rock(x, y)) {
                    double roadY = fixture.roadY()[road++];
                    var peak = MountainPeak.create(new Cell(x, y), neighbors(fixture, x, y),
                            fixture.rock(x, y - 1), random, (a, b) -> roadY);
                    peak.append(random, cones);
                    peaks[y][x] = peak;
                }
            }
        }
        appendSaddles(peaks, random, cones);
        return cones;
    }

    private static void appendSaddles(MountainPeak[][] peaks, DoubleSupplier random, List<MountainCone> cones) {
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                var peak = peaks[y][x];
                if (peak != null) {
                    if (x < 15 && peaks[y][x + 1] != null) {
                        cones.add(peak.saddle(peaks[y][x + 1], random));
                    }
                    if (y < 9 && peaks[y + 1][x] != null) {
                        cones.add(peak.saddle(peaks[y + 1][x], random));
                    }
                }
            }
        }
    }

    private static int neighbors(MountainOracleFixtures.Fixture fixture, int x, int y) {
        return (fixture.rock(x + 1, y) ? 1 : 0) + (fixture.rock(x - 1, y) ? 1 : 0)
                + (fixture.rock(x, y - 1) ? 1 : 0) + (fixture.rock(x, y + 1) ? 1 : 0);
    }

    private static void put(ByteBuffer bytes, double... values) {
        for (double value : values) {
            bytes.putLong(Math.round(value * 1e7));
        }
    }

    private static final class OriginalRandom implements DoubleSupplier {
        private int state = 10271;

        @Override
        public double getAsDouble() {
            state = state * 1664525 + 1013904223;
            return Integer.toUnsignedLong(state) / 4294967296.0;
        }
    }
}
