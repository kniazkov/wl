package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимые двоичные эталоны источника, глубины, тона и поправки уступа оригинального JS. */
class MountainProjectionOracleTest {
    private static final List<Expected> EXPECTED = List.of(
        new Expected(
                "2db7dd6e3b4a7895aff0bda5316a6711a1e7101bf118374d73286bce10428b1a",
                "e6766c1672e8df0ee4ae38bf0dd8845a6784976786d72889d5a83211f92a0ddc",
                "b7550a606de4e81274b7e824ad80c033e33e377812d6bcac66edd33e036f5db1",
                "dae8e8bb319f2d4374302a929fe29e993113dd5fffa11c6158e0e50ff177b45a",
                1427, 52.553263314376856),
        new Expected(
                "ae8dcf2ba11455e8b99629b006245e13be38ddca5b351cb28879e30befeea63f",
                "42b66fbeded7bdc1a786c4f12d61714422a94ec07a793564e29c8e378b5aab81",
                "ac26f0fe8ddda6cd93fffc80dbb1c69198e3bde1d47e749b39fcce7ffb39618c",
                "acac315ca21e9204c9345d254c68e9c6b3d2e768cc312d992cc598b140b3009d",
                621, 48.31303384862525),
        new Expected(
                "508b16c8d2e48497e4388480a7dd6660148958b4101d5999d91d56b8c224a246",
                "963e2f78ca37b9c5e9cc6f51072525767ca23b4fbc11e147eba04016f1594fb3",
                "1b5239733f1dd1f2c087d2b62d8ea080cc0d21df52d9a116893f5721fa7b89c4",
                "e2c19c4813f88075b02a90faa1b83573ee51fdaabdefe779acbf2bc02830d231",
                2126, 51.00615759656022),
        new Expected(
                "6a91d3049688665971ecf65939cd55729b95b6a4ada5e997fa3687b193d0dc47",
                "057cdfb03915a8b259f807e3a8bc0b9f657aa1f751ea9730242d81c86d44b636",
                "96a0dd20c73194900dfe7d3beb0c27f97e5a7796beb2149c56ad30eb42cfbfd7",
                "ebab1ebe8613835914661f46367e4b369ac24daac075d4b6713729a881420f87",
                0, 0),
        new Expected(
                "540a813c7d275be9353c4f1827180ca63109f50e9cc6b37a89540aa02571ad56",
                "4d3e88e38977abebed8a1ba3a6ce19cf0c04fec3e78882edd80d2fed39c18f17",
                "7d78eacf809a52826a0d8e64b2b9da2963d9fa6907a1ffc3a067b5f1467a6bce",
                "e19e9de3ae2314e6bfcb592e32b8bdd2b00a5fd32fb9894efd0600b97ebf5ef9",
                86, 32.189037241516345),
        new Expected(
                "0ca450232202b9cc0d127c0d0e5343ed42335dce3ee17db288712bc5e1debd93",
                "8a7e97756ff3b306ce594697cd6aa386d63ac9a23b6cfe89f291b2ed295171d6",
                "21d155de0d0ce3d18bc67b1b22d03ce07208dc917cdf44b26b64dbcdb9814cd4",
                "f7708b72e757cbc787c0283322b3b6febba0abaf092c28e1fa05769f4fa481d8",
                292, 36.220631035606374)
    );

    @Test
    void allSixOriginalProjectionFieldsMatchExactly() throws NoSuchAlgorithmException {
        int mode = 0;
        for (var fixture : MountainFieldOracleTest.cases()) {
            var projector = new MountainProjector(MountainFieldOracleTest.source(fixture).field());
            int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
            var plan = new MountainProjectionPlan(-4, -4, 581, 365, margin);
            var projection = projector.project(plan);
            assertEquals(EXPECTED.get(mode), digest(projection), "Оригинальная сцена " + mode);
            mode++;
        }
    }

    static Expected digest(MountainProjection projection) throws NoSuchAlgorithmException {
        var plan = projection.plan();
        var sources = MessageDigest.getInstance("SHA-256");
        var depths = MessageDigest.getInstance("SHA-256");
        var tones = MessageDigest.getInstance("SHA-256");
        var boost = MessageDigest.getInstance("SHA-256");
        var bytes = ByteBuffer.allocate(Double.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        int count = 0;
        double max = 0;
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                double depth = projection.depth(x, y);
                assertTrue(depth >= 0);
                max = Math.max(max, depth);
                bytes.putDouble(0, projection.sourceY(x, y));
                sources.update(bytes.array());
                bytes.putDouble(0, depth);
                depths.update(bytes.array());
                bytes.putFloat(0, projection.tone(x, y));
                tones.update(bytes.array(), 0, Float.BYTES);
                boolean boosted = projection.boosted(x, y);
                boost.update((byte) (boosted ? 1 : 0));
                count += boosted ? 1 : 0;
            }
        }
        return new Expected(hex(sources), hex(depths), hex(tones), hex(boost), count, max);
    }

    private static String hex(MessageDigest digest) {
        return HexFormat.of().formatHex(digest.digest());
    }

    record Expected(String source, String depth, String tone, String boost, int count, double max) {
    }
}
