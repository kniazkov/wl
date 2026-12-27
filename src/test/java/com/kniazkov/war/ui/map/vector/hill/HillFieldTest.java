package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HillFieldTest {
    @Test
    void originalAndGeneralizedPinnedNumericOracle() throws NoSuchAlgorithmException {
        for (var fixture : HillOracleFixtures.cases()) {
            var field = fixture.field();
            assertEquals(fixture.bumps(), field.bumpCount(), fixture.name());
            assertEquals(fixture.references(), field.indexedReferences(), fixture.name());
            assertEquals(fixture.maxBucket(), field.maxBucketSize(), fixture.name());
            assertEquals(fixture.parameterDigest(), parameters(field, fixture.name()), fixture.name());
            var result = new Digest(HillOracleGuards.heights(fixture.name()));
            int count = 0;
            for (double y = -4.75; y <= field.height() * 36 + 4.25; y += 2.875) {
                for (double x = -4.25; x <= field.width() * 36 + 4.75; x += 3.125) {
                    double height = field.elevation(x, y);
                    assertTrue(height >= 0 && height <= field.maxHeight());
                    result.add(height);
                    count++;
                }
            }
            assertEquals(fixture.heights(), count);
            assertEquals(fixture.heightDigest(), result.hex(), fixture.name());
        }
    }

    private static String parameters(HillField field, String name) throws NoSuchAlgorithmException {
        var result = new Digest(HillOracleGuards.parameters(name));
        for (var bump : field.bumps()) {
            result.add(bump.x());
            result.add(bump.y());
            result.add(bump.inverseWidth());
            result.add(bump.inverseHeight());
            result.add(bump.cosine());
            result.add(bump.sine());
            result.add(bump.amplitude());
            result.add(bump.margin());
        }
        return result.hex();
    }

    @Test
    void fixedLayoutAndIndependentRegionOrderAreExact() {
        var rows = new String[] {"###....", "####...", "#......", "......#", "...####"};
        var first = new HillField(new HillMask(7, 5, (x, y) -> rows[y].charAt(x) == '#'));
        var second = new HillField(new HillMask(7, 5, (x, y) -> rows[y].charAt(x) == '#'));
        assertEquals(first.bumps(), second.bumps());
        // Замена исходного массива не меняет ни индекс, ни clamped маску.
        rows[0] = ".......";
        assertTrue(first.hill(-200, -100));
        assertTrue(!first.hill(200, -100));
        for (double y = 200; y >= -20; y -= 1.375) {
            for (double x = 270; x >= -20; x -= 2.125) {
                assertEquals(first.elevation(x, y), second.elevation(x, y));
            }
        }
        assertEquals(0, first.elevation(-10_000, -10_000));
        assertEquals(0, first.elevation(10_000, 10_000));
        assertThrows(IllegalArgumentException.class, () -> first.elevation(Double.NaN, 0));
    }

    @Test
    void allSizesHaveLocalFiniteIndexEvenWhenEntireMapIsHills() {
        for (int size : List.of(64, 128, 256)) {
            var map = new WorldMapBuilder(size);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    map.terrain(new Cell(x, y), Terrain.HILLS);
                }
            }
            var field = new HillField(new LandscapeGeometry(map.build()));
            assertEquals(2 * (size + 4) * (size + 4), field.bumpCount());
            assertTrue(field.indexedReferences() <= 16L * field.bumpCount());
            assertTrue(field.maxBucketSize() <= 50);
            assertTrue(field.maxSupportRadius() <= 43);
            assertTrue(field.maxHeight() > 15 && field.maxHeight() < 100);
            assertTrue(field.payloadBytes() <= 16L * 1024 * 1024);
            assertTrue(field.elevation(size * 18.0, size * 18.0) <= field.maxHeight());
        }
    }

    @Test
    void emptyFieldAndCanceledPreparation() {
        var flat = new HillField(new LandscapeGeometry(new WorldMapBuilder(64).build()));
        assertEquals(0, flat.bumpCount());
        assertEquals(0, flat.maxHeight());
        assertEquals(0, flat.maxSupportRadius());
        assertEquals(0, flat.elevation(100, 100));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class,
                    () -> new HillField(new HillMask(32, 32, (x, y) -> true)));
        } finally {
            Thread.interrupted();
        }
    }

    private static final class Digest {
        private final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        private final ByteBuffer bytes = ByteBuffer.allocate(Long.BYTES).order(ByteOrder.LITTLE_ENDIAN);

        private final Map<Integer, Double> guards;
        private int index;

        private Digest(Map<Integer, Double> guards) throws NoSuchAlgorithmException {
            this.guards = guards;
        }

        private void add(double value) {
            var expected = guards.get(index++);
            if (expected != null) {
                assertEquals(expected, value, 1e-10);
                bytes.putLong(0, Math.round(expected * 1e8));
            } else {
                bytes.putLong(0, Math.round(value * 1e8));
            }
            digest.update(bytes.array());
        }

        private String hex() {
            return HexFormat.of().formatHex(digest.digest());
        }
    }
}
