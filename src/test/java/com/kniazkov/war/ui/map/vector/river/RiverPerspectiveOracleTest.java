package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Независимые отсчёты JavaScript из закреплённого river.html. */
final class RiverPerspectiveOracleTest {
    @Test
    void projectionAndMaterialBasisMatchSourceJavascript() throws Exception {
        var geography = fixture();
        var shoreline = new Shoreline(geography);
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
                getClass().getResourceAsStream("/river/perspective.tsv")), StandardCharsets.UTF_8))) {
            int count = 0;
            for (String row = reader.readLine(); row != null; row = reader.readLine()) {
                var fields = row.split("\\t");
                double[] v = Arrays.stream(fields, 1, fields.length).mapToDouble(Double::parseDouble).toArray();
                if ("P".equals(fields[0])) {
                    projection(v);
                } else {
                    material(v, geography, shoreline);
                }
                count++;
            }
            assertEquals(312, count);
        }
    }

    private static LandscapeGeometry fixture() {
        var b = new WorldMapBuilder(64);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                b.terrain(new Cell(x, y), Terrain.values()[(x * 7 + y * 11) % 7]);
            }
        }
        return new LandscapeGeometry(b.build());
    }

    private static void projection(double[] v) {
        var chord = new float[RiverStrokes.STRIDE];
        for (int i = 0; i < 6; i++) {
            chord[i] = (float) v[i];
        }
        var query = new RiverPerspectiveProjection(v[6], v[7]);
        query.consider(chord, 0, 12.5f, 100000);
        var p = query.point();
        assertEquals(v[8], p.distance(), 1e-9);
        assertEquals(v[9], p.travel(), 1e-9);
        assertEquals(v[10], p.transverse(), 1e-9);
        assertEquals(v[11], p.tangentX(), 1e-9);
        assertEquals(v[12], p.tangentY(), 1e-9);
    }

    private static void material(double[] v, LandscapeGeometry geography, Shoreline shore) {
        int x = (int) v[0];
        int y = (int) v[1];
        var weights = RiverWeights.at(geography, x, y);
        assertEquals((float) v[8], weights.hill());
        assertEquals((float) v[9], weights.stone());
        assertEquals((float) v[10], weights.wood());
        var p = new RiverChannelPoint(v[4], v[2], v[3], 1, 0);
        var blend = RiverFieldMath.blend(v[4], v[5]);
        assertEquals(v[11], RiverFieldMath.ripple(x + 4, y + 4, p, weights.stone(), shore::noiseAt), 1e-10);
        assertEquals(v[12], blend.distance(), 1e-10);
        assertEquals(v[13], blend.inland(), 1e-10);
        assertEquals(v[14], RiverFieldMath.bankFace(v[6], v[7], shore.noiseAt((x + 4) / 16.0,
                (y + 4) / 15.0)), 1e-10);
    }
}
