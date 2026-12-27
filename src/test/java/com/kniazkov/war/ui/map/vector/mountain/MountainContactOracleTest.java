package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MountainContactOracleTest {
    private static final List<String> TOE = List.of(
            "f2365ab19e2ee65340d93548a23502edf8cf6589b648458ed9480c216950cd8b",
            "c3fb87980f6efe7f6d8bb29a5a8c98f71c906d7b71b3f0e867defc50e3bccb17",
            "0d7b4170bdfefa4c2c45b87d13b33c427872ca7f02cdf940ab7541a63fcb4357",
            "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
            "033b86bf33561d6b0fa087aa81613b943bb10063a2c32b565742fc1cf2c9a03c",
            "c82cffa6e8bfba67f242f06dd862d53edcd6ce8f572c8a692b02db38d4cb3e2f");
    private static final List<String> SHADOW = List.of(
            "2fc1933ec330a81a77fba723068bb8d4e3d640c89eb6b714e68e738e01668ecf",
            "83bd885f280bf478bda4ca54dbd9df3b45d345e8b2abdc2689267f597bf7bf7f",
            "24a666749fd20f123a48b3ba0a85ec7240b9ba442e2cf431ca50a4d03388408d",
            "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
            "e34f08010ff24ce24bd4d6609efcda18ef75812641c01ac41bdf2cea08ee53e8",
            "9a88b1105eaf67e1bc891b9502eb5d7e05c0f72ad88ff75647395343e39c0118");

    @Test
    void originalContactFieldsMatchAllSixScenesBitForBit() throws IOException, NoSuchAlgorithmException {
        int mode = 0;
        for (var fixture : MountainFieldOracleTest.cases()) {
            var source = MountainFieldOracleTest.source(fixture);
            var projector = new MountainProjector(source.field());
            int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
            var plan = new MountainContactPlan(new MountainProjectionPlan(-4, -4, 581, 365, margin));
            var masker = new MountainMasker(source.domain(), source.noise(),
                    new MountainMaskOracleTest.Demo(fixture, MountainMaskOracleTest.road(mode)));
            var mask = masker.mask(projector.project(plan.maskPlan()));
            var contact = masker.contacts().contact(plan, mask);
            assertEquals(TOE.get(mode), digest(contact, true), "toe " + mode);
            assertEquals(SHADOW.get(mode), digest(contact, false), "shadow " + mode);
            mode++;
        }
    }

    private static String digest(MountainContactField field, boolean toe) throws NoSuchAlgorithmException {
        var digest = MessageDigest.getInstance("SHA-256");
        var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        var plan = field.plan().output();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                bytes.putFloat(0, toe ? field.toe(x, y) : field.shadow(x, y));
                digest.update(bytes.array());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
