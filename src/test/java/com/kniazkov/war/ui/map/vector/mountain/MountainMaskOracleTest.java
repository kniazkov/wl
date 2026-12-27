package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MountainMaskOracleTest {
    private static final List<String> BASE = List.of(
            "2dc88145119c593daf8171e3e173b0e6fcccd2539148609a6caaa70e9cee00f1",
            "8e8f946af214deb09ed832581f95ab45b8d22049df771cba77d4a0dcc2a212a6",
            "baa2e2760a499ecb9aca30a4f334234e205cebb911c53fc08630f40b2b006b39",
            "e7454df1484b6415f8a35bd8ea6b4387872463a78fc56dc3a14c594eb2614e16",
            "a6b65a8cc01c934f72d52b471c73acb887d5aa0c9e74df58b9585159ad7ff16e",
            "020057342b9cbc682baabfd6d05eed1ddbb8d4aeb43d02bba93a32b61eab3de5");
    private static final List<String> TONE = List.of(
            "6eeb4ef1717bb68e7e544ba95270b5707060b82b5fa58e7a1c381355a1817d55",
            "4a6cee6285307aa3719fd6282989ee421108bb9d37831b3fbe9291b3d262ed7b",
            "006576660f5894d7e27241dae5dfd2507255bfc7a306afddb7d2b32727f52964",
            "25f99bb1f3d5ad9ba59e6e5918c8095d3c10125836ddab6f1d264b28fb08f367",
            "06e69a48df177021496ae7f0957675196968e457ffe104bdcfd2103d783c625e",
            "34010d6efd38f1560763c77295657b473154ff2f297c7f9c347b762cca7a795b");

    @Test
    void allOriginalFloat32VisibilityFieldsMatchExactly() throws IOException, NoSuchAlgorithmException {
        int mode = 0;
        for (var fixture : MountainFieldOracleTest.cases()) {
            var source = MountainFieldOracleTest.source(fixture);
            var projector = new MountainProjector(source.field());
            int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
            var plan = new MountainProjectionPlan(-4, -4, 581, 365, margin);
            var mask = new MountainMasker(source.domain(), source.noise(), new Demo(fixture, road(mode)))
                    .mask(projector.project(plan));
            assertEquals(BASE.get(mode), digest(mask, true), "base " + mode);
            assertEquals(TONE.get(mode), digest(mask, false), "a " + mode);
            mode++;
        }
    }

    private static ByteBuffer road(int mode) throws IOException {
        if (mode >= 3) {
            return null;
        }
        // Компактный числовой вход из оригинального roadGeometry, не его переизобретение.
        try (var input = Objects.requireNonNull(MountainMaskOracleTest.class
                .getResourceAsStream("/mountain/mode-" + mode + "-road.txt"))) {
            return ByteBuffer.wrap(Base64.getMimeDecoder().decode(input.readAllBytes()))
                    .order(ByteOrder.LITTLE_ENDIAN);
        }
    }

    private static String digest(MountainMask mask, boolean base) throws NoSuchAlgorithmException {
        var digest = MessageDigest.getInstance("SHA-256");
        var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        var plan = mask.plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                bytes.putFloat(0, base ? mask.base(x, y) : mask.tone(x, y));
                digest.update(bytes.array());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    /** Только адаптер числового эталона: точная горизонтальная ось оригинальной сцены. */
    private record Demo(MountainOracleFixtures.Fixture fixture, ByteBuffer road) implements MountainMaskRules {
        @Override
        public boolean rock(int column, int row) {
            return fixture.rock(column, row);
        }

        @Override
        public Clearance clearance(int x, int y, double depth) {
            double roadY = road == null ? -1000 : road.getDouble((x + 4) * Double.BYTES);
            boolean near = y + depth > roadY + 8;
            return new Clearance(near, near ? y + depth - roadY - 8 : roadY - y - 8);
        }

        @Override
        public boolean protectedPoint(int x, int y) {
            return false;
        }
    }
}
