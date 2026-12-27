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

class MountainScreeOracleTest {
    private static final List<String> SHA = List.of(
            "8c3cb7c1ffa12914b8d4c45c1ea790d0c521ebaca2a4587c5b6e112d57f5509e",
            "37d68397111c9dfe3aec2a58d8ff04e64354394c6710a982994ee2127ce6bc9f",
            "9f6db1275f5eff62fdc5d1cdd120f89b41d00b45ea844f2f8cde8e279dcb4f90",
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            "d8b52e3d3bc7ee91ca263a7d8f5294340fed88bfe6105ed48fad51b58fcd572f",
            "b936ea423b1ae27c734124c7ac06860b45cfd526a46665347dc34cffe9b57824");
    private static final List<Integer> COUNT = List.of(754, 497, 1117, 0, 116, 274);

    @Test
    void independentJsWorldOwnerRadiusColorRoundedVerticesAndFootprints() throws IOException,
            NoSuchAlgorithmException {
        int mode = 0;
        for (var fixture : MountainFieldOracleTest.cases()) {
            var source = MountainFieldOracleTest.source(fixture);
            var projector = new MountainProjector(source.field());
            int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
            var plan = new MountainScreePlan(new MountainProjectionPlan(-4, -4, 581, 365, margin));
            var road = MountainMaskOracleTest.road(mode);
            var masker = new MountainMasker(source.domain(), source.noise(),
                    new Demo(new MountainMaskOracleTest.Demo(fixture, road), road));
            var mask = masker.mask(projector.project(plan.contacts().maskPlan()));
            var contact = masker.contacts().contact(plan.contacts(), mask);
            var digest = MessageDigest.getInstance("SHA-256");
            var fragments = new java.util.concurrent.atomic.AtomicInteger();
            masker.scree().visit(plan, mask, contact, fragment -> {
                digest.update(bytes(fragment));
                fragments.incrementAndGet();
            });
            assertEquals(COUNT.get(mode), fragments.get(), "Количество " + mode);
            assertEquals(SHA.get(mode), HexFormat.of().formatHex(digest.digest()), "Оригинал " + mode);
            mode++;
        }
    }

    static byte[] bytes(MountainScreeFragment fragment) {
        var data = ByteBuffer.allocate(145).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(fragment.x()).putInt(fragment.y()).putDouble(fragment.radius())
                .put((byte) (fragment.light() ? 1 : 0));
        var box = fragment.footprint();
        data.putInt(box.left()).putInt(box.top()).putInt(box.right()).putInt(box.bottom());
        for (var p : List.of(new Point(-1, 0), new Point(.7, .52), new Point(1.44, .22),
                new Point(-.28, -.95), new Point(1, -.12), new Point(.35, .23), new Point(0, -.4))) {
            data.putDouble(normalize(fragment.coordinate(fragment.x(), p.x())));
            data.putDouble(normalize(fragment.coordinate(fragment.y(), p.y())));
        }
        return data.array();
    }

    private static double normalize(double value) {
        return value == 0 ? 0 : value;
    }

    /** Только эталонная горизонтальная дорога: числовое поле контакта сохраняется оригинальным. */
    record Demo(MountainMaskOracleTest.Demo source, ByteBuffer road) implements MountainMaskRules {
        @Override
        public boolean rock(int column, int row) {
            return source.rock(column, row);
        }

        @Override
        public Clearance clearance(int x, int y, double depth) {
            return source.clearance(x, y, depth);
        }

        @Override
        public boolean protectedPoint(int x, int y) {
            return false;
        }

        @Override
        public boolean screeExcluded(MountainScreeFragment fragment) {
            var box = fragment.footprint();
            for (int y = box.top(); y <= box.bottom(); y++) {
                for (int x = box.left(); x <= box.right(); x++) {
                    double roadY = road == null ? -1000 : road.getDouble(Math.clamp(x + 4, 0, 584) * 8);
                    if (Math.abs(y - roadY) <= 10) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private record Point(double x, double y) {
    }
}
