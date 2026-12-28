package com.kniazkov.war.ui.map.vector.water;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимая численная проверка исходной кромки до топологической поправки. */
class ShorelineOracleTest {
    private static final List<String> HASHES = List.of(
            "8836b1fea66cf136cae116ddf680a1e178079efc41327f94a5bde4c3a14c3f96",
            "b52cf3964da5b9cfa5308c6732cc39f2041da0d2e13a6074725c6044246c9397",
            "23b1c1d19b88a72a59859ea1ca82794d9299612418708275d4fdcf59736b0c25",
            "3c7be57ab3c93799d5687fdcfe75210a051aa21014f3414e6720020c553fcadf",
            "115a45e549590984ed25170997d9967d4c79f3074a6e438fe047817ca50b384d",
            "0889e25a0c26b239e761b49b2c923daf0534ad3aa7691605cfa5a80794e3b790",
            "2a30d36e99fc299851639c09463efe947422209249da365084787254c0794545",
            "463a301859a9a611b018a5c9a547678834803b220a798a01766711887be9571c",
            "5b38acfcefb2606bec9fd43716c0846de92592eb3c05e4b4bb2871cb40ea72ab");

    @Test
    void pinnedPerturbationMatchesAllOriginalInteriorFloat32Nodes() throws NoSuchAlgorithmException {
        int mode = 0;
        for (var chart : ShoreOracleFixtures.cases()) {
            var source = chart.source();
            var line = new Shoreline(source, 84615 + 375 * mode);
            var plan = new ShorePlan(-3, -3, 580, 364);
            var field = line.sample(plan);
            var digest = MessageDigest.getInstance("SHA-256");
            var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            for (int y = plan.top(); y < plan.bottom(); y++) {
                for (int x = plan.left(); x < plan.right(); x++) {
                    float original = (float) line.original(field.base(), x, y);
                    bytes.putInt(0, Float.floatToRawIntBits(original));
                    digest.update(bytes.array());
                }
            }
            assertEquals(HASHES.get(mode), HexFormat.of().formatHex(digest.digest()), "Сцена " + mode++);
        }
    }

}
