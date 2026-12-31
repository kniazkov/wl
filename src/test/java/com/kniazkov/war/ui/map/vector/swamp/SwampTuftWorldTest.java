package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальная география: независимый поток владельцев, выбор и сухие корни. */
final class SwampTuftWorldTest {
    @Test
    void selectedGeometryMatchesIndependentSeededWorldOracle() throws IOException, NoSuchAlgorithmException {
        var rows = new ArrayList<String>();
        for (int mode = 0; mode < 3; mode++) {
            var geography = SwampReference.geography(mode);
            var landscape = new SwampLandscape(geography, new RiverLandscape(geography));
            var renderer = renderer(mode, landscape);
            var tile = tile(mode);
            var stands = renderer.stands(tile);
            var distance = landscape.distance(tile.field());
            var keys = new HashSet<Long>();
            for (var tuft : stands) {
                assertTrue(distance.applyAsDouble(tuft.x(), tuft.y()) < 0);
                assertTrue(keys.add(tuft.priority()));
                assertFalse(stands.stream().anyMatch(other -> !other.equals(tuft) && other.overlaps(tuft)));
            }
            assertFalse(stands.isEmpty());
            assertTrue(stands.stream().anyMatch(tuft -> tuft.heads() > 0));
            assertEquals(stands.stream().sorted(SwampTuft.ORDER).toList(), stands);
            rows.add(row(mode, stands, renderer));
            // Независимо от того, с какой стороны запрашивается общая область,
            // любой корень в пересечении внутренних запасов имеет тот же приоритет.
            var other = new SwampTuftTile(tile.column() + 1, tile.row());
            var adjacent = renderer.stands(other);
            assertEquals(stands.stream().filter(other::paints).toList(),
                    adjacent.stream().filter(tile::paints).toList());
        }
        assertEquals(SwampReference.lines("tuft-world.tsv"), rows);
    }

    static SwampTuftTile tile(int mode) {
        return new SwampTuftTile(mode == 2 ? 3 : 1, 1);
    }

    static SwampTuftRenderer renderer(int mode, SwampLandscape landscape) throws IOException {
        var geography = SwampReference.geography(mode);
        long fingerprint = geography.fingerprint();
        var random = new SwampRandom((int) (fingerprint ^ (fingerprint >>> 32)) ^ 2893);
        return new SwampTuftRenderer(geography, landscape, new SwampNoise(random));
    }

    static String row(int mode, List<SwampTuft> stands, SwampTuftRenderer renderer)
            throws NoSuchAlgorithmException {
        var shadows = new ArrayList<String>();
        var plants = new ArrayList<String>();
        for (var tuft : stands) {
            var shapes = renderer.geometry(tuft);
            shapes.shadows().stream().map(SwampTuftOracleTest::shape).forEach(shadows::add);
            shapes.plants().stream().map(SwampTuftOracleTest::shape).forEach(plants::add);
        }
        var positions = stands.stream().map(tuft -> SwampTuftOracleTest.stand(tuft) + "," + tuft.priority()).toList();
        return mode + "\t" + stands.size() + "\t" + SwampTuftOracleTest.hash(positions) + "\t"
                + shadows.size() + "\t" + SwampTuftOracleTest.hash(shadows) + "\t" + plants.size() + "\t"
                + SwampTuftOracleTest.hash(plants) + "\t" + stands.stream().mapToInt(SwampTuft::heads).sum();
    }
}
