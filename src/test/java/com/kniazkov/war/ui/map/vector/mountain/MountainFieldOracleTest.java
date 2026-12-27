package com.kniazkov.war.ui.map.vector.mountain;

import java.util.ArrayList;
import java.util.List;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Точные двоичные эталоны Float32 оригинального mountainRange() до проекции. */
class MountainFieldOracleTest {
    private static final List<String> BASE = List.of(
            "0e2dcabbd7da3a7b50094f8ed742183100307ee79cdd641fe74d41e816fd876d",
            "40314f0dc311425ab7f98280b001f3be2d88f43a8275f6c5490c042947194549",
            "d4ac30367cc7c4df35079237e0366117fb744a5df697fd6ba234d93d66c2f169",
            "87f2ac35dcb26ec2a3bcc847cbcc1ee8e2240a97448b2ee57ead02901b980d7c",
            "3a37291aebb6162d5fc0ff585c14b140639e1cdfa9320660fec9d53333780036",
            "43528bac5a220853e5c695d8ecbbb96ddd391bf8994ef311ea3f05e5a3530c3c");
    private static final List<String> HEIGHT = List.of(
            "ca73e529713345165c4e118f86c6db1f0c56e6089990a209c43f2026c697063d",
            "41f233a550ecc242a52f244ab706def97908889a3ab77e3c211bfdf188faab2d",
            "334c6a5c6bd460915110050ae41e3436e2c8477abf4788cf67ccf8aa202e0bcd",
            "87f2ac35dcb26ec2a3bcc847cbcc1ee8e2240a97448b2ee57ead02901b980d7c",
            "266f7079954e74456ba63e6f119528026b7993fa5d4c9d6293dba0c66fabca66",
            "26a8c11e072279d9569a64bbe50da40d766c483e08a568da14af9bbee238e12f");
    private static final List<String> NOISE = List.of(
            "29a85f19fbaa0fc80bf9791b23fc8cacdde9d400a1df5c6799e1af76766a88b9",
            "f5b5138558ee7317109e987fa0f4316b5c343665f8848ac9ee18667452882a56",
            "3b2b8051932d7dd3cefba4e0e1d0f4fd51dd3819c783c9d18bc117f966316a52",
            "8c3c896bc7c3dfd2e866b35116844c8c19972fd2f2ef0a0ad7fd4ef1950a6852",
            "ed4dd82c300035c65d9770781230cc3d3ab8fdaf5043112db3bae6ebf5d33fae",
            "a51777c8291642b14b2473fae7ed4371f96c7dbdd8813e45fdc126eb2162e8a1");

    @Test
    void allSixOriginalFloat32FieldsMatchExactly() throws NoSuchAlgorithmException {
        int mode = 0;
        for (var fixture : cases()) {
            var oracle = source(fixture);
            var plan = new MountainFieldPlan(-4, -4, 581, 429);
            var base = new MountainBase(plan, oracle.domain(), oracle.index(), oracle.cones());
            var field = oracle.field();
            var height = field.sample(plan);
            assertEquals(BASE.get(mode), digest(plan, base::value), "block " + mode);
            assertEquals(HEIGHT.get(mode), digest(plan, (x, y) -> {
                float z = height.height(x, y);
                assertTrue(z >= 0 && z <= field.maxHeight());
                return z;
            }), "z " + mode);
            assertEquals(NOISE.get(mode), digest(new MountainFieldPlan(0, 0, 256, 256),
                    (x, y) -> (float) oracle.noise().value(x, y)), "table " + mode);
            mode++;
        }
    }

    static Source source(MountainOracleFixtures.Fixture fixture) {
        var cones = MountainOracleTest.originalSequence(fixture);
        var index = new MountainIndex(16, cones);
        var domain = new MountainDomain(16, 10);
        var noise = new MountainNoise(10271, draws(fixture));
        var field = new MountainField(domain, cones, index, noise);
        return new Source(domain, cones, index, noise, field);
    }

    private static int draws(MountainOracleFixtures.Fixture fixture) {
        int count = 0;
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                if (fixture.rock(x, y)) {
                    // Четыре параметра, условный предел высоты, угол, семь отрогов по четыре числа.
                    count += 33 + (fixture.rock(x, y - 1) ? 0 : 1);
                    // Пять случайных значений на каждую кардинальную седловину.
                    count += (fixture.rock(x + 1, y) ? 5 : 0) + (fixture.rock(x, y + 1) ? 5 : 0);
                }
            }
        }
        return count;
    }

    static List<MountainOracleFixtures.Fixture> cases() {
        var result = new ArrayList<>(MountainOracleFixtures.cases());
        var flat = "................";
        result.add(new MountainOracleFixtures.Fixture(new String[] {
            flat, flat, flat, flat, "........#.......", flat, flat, flat, flat, flat
        }, new double[] {-1000}, 8, ""));
        result.add(new MountainOracleFixtures.Fixture(new String[] {
            "##.............#", "...............#", flat, flat, flat, flat, flat, flat, flat, flat
        }, new double[] {-1000, -1000, -1000, -1000}, 34, ""));
        return result;
    }

    private static String digest(MountainFieldPlan plan, Sample sample) throws NoSuchAlgorithmException {
        var digest = MessageDigest.getInstance("SHA-256");
        var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                bytes.putFloat(0, sample.value(x, y));
                digest.update(bytes.array());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @FunctionalInterface
    private interface Sample {
        float value(int x, int y);
    }

    record Source(MountainDomain domain, List<MountainCone> cones, MountainIndex index,
                  MountainNoise noise, MountainField field) {
    }
}
