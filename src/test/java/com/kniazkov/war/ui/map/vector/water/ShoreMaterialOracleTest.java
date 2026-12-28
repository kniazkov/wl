package com.kniazkov.war.ui.map.vector.water;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Независимый побитовый oracle всех семи исходных полей water.html. */
class ShoreMaterialOracleTest {
    private static final List<List<String>> HASHES = List.of(
            List.of(
                    "e70d7eaf0295f8e27508076da153e084df6f289292b76cf26be4fbdd00e87899",
                    "003c725beb6326bc5b8944fbd126cc7a9ba4677d93b16d45629777184d0285b4",
                    "ce8a0f2b8a18736159c22c06c6f82a4fdde4cb5382412004d845ada4802f2ee9",
                    "95f0da211010876f4cbbc939824c09e62648f42b0c42a5fe44ef163e79a271aa",
                    "2855cc553908aa247cb132fd235cdfed7ba7826b31ef8300c58137bfe53aface",
                    "2eaae8c88b9b7cdd9d599edb55db5c6193108e98562fbaafd0a230fbe3c66c5e",
                    "f950f37d3a3438fc297d6529660df17e062e7c18c515357369cf820075ef0fb3"),
            List.of(
                    "59a691c160214aafb4507914635e1c7696f55c2a7c4158427da3406bc3bf1c02",
                    "e18e9be68825545f821af218f415f9b39171f656565613c9ef22383ecdb82d3a",
                    "683966789b12bea78498c2137e9e20232c049a466b19a05e867a50d61812cf99",
                    "91660382f1ad373ff301489806451245f3de7dfe7dc56e2929e53e369a345831",
                    "9155ae91b7794d554c0301818ed9fc6dcbf4bc561711c3ee1d0570be85f510c6",
                    "1437adeb796107780befe4fbdc603053f990f936689e7cc409ce722d498e4a12",
                    "a5638c99f5b9d943975a5019a48d43266fa0a63bf0b50f045a69c638ac6716eb"),
            List.of(
                    "5946539ca0310595f8be20f59a14bc977aa10f5a1211a1a38c4180b2dd81cac2",
                    "5a30ad015d02a52525e98b32f52384fd443a2b14adb25ecf9c4ccfcd646a5b91",
                    "4475a0890e840cef69afe651ea046892bc7c9107abfc9aa00c53d02e75a1c9b4",
                    "8729f0bdcfb3192d38d5da926764ed28bbe9718ea7074121ead77108f8a055a9",
                    "61a342d124caa27ce37face60c0faf609b41a63c5a0b4b75a953d0efc0306089",
                    "cb1476afeb896bf02577975c52bce88653ce3c0dd151a8542647761f10a1d3a7",
                    "02481b8bbccffa3a23c2ebe065b3b7c5881a1d6b7a1d75e3ac9e86d728bc5adb"),
            List.of(
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8"),
            List.of(
                    "897f8b4960a908f8d25496dfb177b5a48eccf24556c2a5637a9f92f21fca3f31",
                    "9ab9af7a181cc0c3a42a5832b67db44cf53fd999ddb272d385c192f9b3875277",
                    "a3c6b5a34b9a833834e79cbd8409cb5e6025c5a99a2623d5047ca9ea0ee4cc22",
                    "673f4b32f62dd80c3013e8c608da8778c0d54f73874d23de96e2e46d77459c1d",
                    "d28bfbc8dfb4c4dfa508f5ded0f10f012d5bef3fee4a643f99bfaac34e57dcab",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8",
                    "60a33eafd37b366d8b4d9cf77b9791263e95bcc5620603d6f7ab67237b86e9b8"),
            List.of(
                    "f520dccccc20b6ec45e11a619d957cf6112a73d6ba0ad27b376e74fc890f097e",
                    "dffbc4d4b2859868964d6f61b41c96cd5d08ebc1f1da9fc4506de66c48d62689",
                    "64c4378ba9a0c946a2be6fb3f13f20c0b9f05671b597aca31c349cb81942263f",
                    "9ca7e12a99b456a252163c0ef66e9a7b0d7ef9072570ee35fde2a058c931bf06",
                    "bc1b7bd209ebd39030f47b241c82b2149efe378b0fd734aa3cec17d2bdb77d5a",
                    "abae791d6cc264a8e646cae05d887303a4c8c721e2a1ca5cc6ffbeb69fffbe62",
                    "976a7d12ea2e1c4358a9b2724f88ec205ac58035beb16e262d9f29a606a21d48"),
            List.of(
                    "a3ad39a5e81ac3b0d6071ab0b5751f2e7dc784b0b16835c17555b5923f10d929",
                    "0d212528113ebea34da55cb2170ec4b6e8b0d90d6e8f7501c324291c8722ecab",
                    "d83ad7d1c0445096beac21228c9945be81ae4061a421e8db1560d3faad0dcce6",
                    "b07ecb00fa70fb0f3bb2bbe43a4a759fa8fdcbba27c3f74282a30bd6ef1dba77",
                    "00e0d31b560e5d6eacbfb6060bd4d6351ae04a82ce67a03beb17e73153875ae8",
                    "189a27b25deafc47ab2a18651ce807416ead69a0eea816739d42476aab4b914c",
                    "04fd926cf9b13374bc9f2bf6618f2fface5f20212e60b53aec63705e1f63aedd"),
            List.of(
                    "5e9a97998366ed106c654906e1806bfbed85798739a6b09d0369508af53f2e4b",
                    "0485c56cb83f3adfb1ee326b3f34de6320f1e2b14ee7dc38bb0decb1882d4501",
                    "d19bf09cca8438d956aeacd834caf28acdc8e35a197d8ff8d67eb85403a7e93c",
                    "87afcdcf072313ebaafb6120d40c4f6f47db3a1e5468918f06d3b77d4fcae558",
                    "36d0d6860cc56f36aa7058001632b487edc42b3b272828eae490b06f5004a7b4",
                    "8147223fc25e532080184042d4ec3c4440870ffa4e68d20a5de9bacf472a9f48",
                    "97ae7621b1751ae9c0628c9b9eff422e72b16ca4c1a04f0f59e8956d648a20b7"),
            List.of(
                    "301d58a90d4e5727d36f532a62f1aa361fd05e69676780ce6644c3b26f6109e7",
                    "d74fda447c16819738db0e5c5e754695fd0aa844b67896fe487d69274c670a5f",
                    "717fc61ca10f01dafdbaacefcc7d15a14295b3b94c2be018595cac59a239f324",
                    "f4ffd6a9298b19cbad6f191ca0ede4bf6c560245cad37a3557c82ef55e243cd5",
                    "b0814baeb2c891d7c50ed4741f2ca547373de115069f81bb1166343434d3af56",
                    "227b7accdf8b3af1064f307f45e6469c5b16bc8a3e1efd1fd289371cf669709a",
                    "8bb09e73813b2bbaf78e2f266dce21a94355f94616fd475f49db62ee97e79a8c"));

    @Test
    void allOriginalMaterialNodesOnNineChartsMatchPinnedJavascript() throws NoSuchAlgorithmException {
        int mode = 0;
        int unchanged = 0;
        int repaired = 0;
        for (var chart : ShoreOracleFixtures.cases()) {
            var line = new Shoreline(chart.source(), 84615 + 375 * mode);
            var plan = new ShorePlan(-3, -3, 580, 364);
            var materials = line.materials(plan);
            var digests = digests();
            var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
            for (int y = plan.top(); y < plan.bottom(); y++) {
                for (int x = plan.left(); x < plan.right(); x++) {
                    boolean equal = compare(line, materials, digests, bytes, x, y);
                    if (equal) {
                        unchanged++;
                    } else {
                        repaired++;
                    }
                }
            }
            assertEquals(HASHES.get(mode), digests.stream()
                    .map(digest -> HexFormat.of().formatHex(digest.digest())).toList(), "Сцена " + mode++);
        }
        assertTrue(unchanged > 1_800_000);
        assertTrue(repaired > 0);
    }

    private static boolean compare(Shoreline line, ShoreMaterials materials, List<MessageDigest> digests,
            ByteBuffer bytes, int x, int y) {
        var base = materials.shore().base();
        double original = line.original(base, x, y);
        double repaired = line.precise(base, x, y);
        boolean equal = Double.doubleToLongBits(original) == Double.doubleToLongBits(repaired);
        for (var material : ShoreMaterial.values()) {
            float value = materials.value(material, x, y, original);
            bytes.putInt(0, Float.floatToRawIntBits(value));
            digests.get(material.ordinal()).update(bytes.array());
            if (equal) {
                assertEquals(Float.floatToRawIntBits(value),
                        Float.floatToRawIntBits(materials.value(material, x, y)));
            }
        }
        return equal;
    }

    private static List<MessageDigest> digests() throws NoSuchAlgorithmException {
        var result = new ArrayList<MessageDigest>();
        for (int i = 0; i < ShoreMaterial.values().length; i++) {
            result.add(MessageDigest.getInstance("SHA-256"));
        }
        return result;
    }
}
