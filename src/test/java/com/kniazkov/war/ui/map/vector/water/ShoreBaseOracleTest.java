package com.kniazkov.war.ui.map.vector.water;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Все узлы исходной сетки, без допусков даже для отрицательного нуля. */
class ShoreBaseOracleTest {
    @Test
    void originalNineChartsMatchAllFiveFloat32Fields() throws NoSuchAlgorithmException {
        var plan = new ShorePlan(-4, -4, 581, 365);
        int mode = 0;
        for (var chart : ShoreOracleFixtures.cases()) {
            var source = chart.source();
            var sampler = new ShoreSampler(source);
            var field = new ShoreBase(source).sample(plan);
            var actual = List.of(digest(plan, sampler::distance), digest(plan, field::distance),
                    digest(plan, field::hill), digest(plan, field::stone), digest(plan, field::wood));
            assertEquals(chart.hashes(), actual, "Сцена " + mode);
            mode++;
        }
    }

    private static String digest(ShorePlan plan, Sample sample) throws NoSuchAlgorithmException {
        var digest = MessageDigest.getInstance("SHA-256");
        var bytes = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                bytes.putInt(0, Float.floatToRawIntBits(sample.value(x, y)));
                digest.update(bytes.array());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    @FunctionalInterface
    private interface Sample {
        float value(int x, int y);
    }
}
