package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.DoubleBinaryOperator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимые Float32 значения девяти материалов и координат проб исходного JavaScript. */
final class RiverMaterialOracleTest {
    @Test
    void allNineSourceFieldsAndShadowOffsetsMatchPinnedJavascript() throws Exception {
        var shore = new Shoreline(new LandscapeGeometry(new WorldMapBuilder(64).build()));
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                getClass().getResourceAsStream("/river/materials.tsv")), StandardCharsets.UTF_8))) {
            int count = 0;
            for (String row = reader.readLine(); row != null; row = reader.readLine()) {
                var fields = row.split("\\t");
                double[] v = Arrays.stream(fields, 0, 20).mapToDouble(Double::parseDouble).toArray();
                verify(v, fields[20], shore::noiseAt);
                count++;
            }
            assertEquals(384, count);
        }
    }

    private static void verify(double[] v, String positions, DoubleBinaryOperator noise) {
        var probes = new ArrayList<String>();
        double shadow = RiverShadow.at((x, y) -> {
            probes.add(x + "," + y);
            return bank(x, y);
        }, noise, (int) v[0], (int) v[1]);
        assertEquals("-".equals(positions) ? "" : positions, String.join(";", probes));
        assertEquals(v[10], shadow, 1e-12);
        var p = new RiverMaterialPoint(v[0] + 4, v[1] + 4, new RiverFieldPoint(
                new RiverChannelPoint(0, v[8], v[9], 1, 0), (float) v[2], (float) v[2],
                (float) v[3], (float) v[4], new RiverWeights((float) v[5], (float) v[6], (float) v[7])));
        var materials = RiverMaterial.values();
        for (int i = 0; i < materials.length; i++) {
            assertEquals((float) v[11 + i], (float) materials[i].evaluate(p, noise, () -> shadow),
                    materials[i].name() + " at " + v[0] + "," + v[1]);
        }
    }

    private static RiverWeights bank(int x, int y) {
        if (Math.floorMod(x * 3 + y * 5, 11) - 5 > -.4) {
            return null;
        }
        return new RiverWeights(weight(x * 7 + y * 3, 19), weight(x * 3 + y * 5, 23),
                weight(x * 5 + y * 7, 29));
    }

    private static float weight(int value, int divisor) {
        return (float) ((double) Math.floorMod(value, divisor) / divisor);
    }
}
