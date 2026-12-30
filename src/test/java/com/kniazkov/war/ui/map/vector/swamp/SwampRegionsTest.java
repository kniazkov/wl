package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет действительную географию, а не координаты эталонного SVG. */
final class SwampRegionsTest {
    @Test
    void isolatedGroundHasIrregularPuddlesAndNoRemoteHalo() {
        var builder = new WorldMapBuilder(64);
        var owner = new Cell(8, 8);
        builder.terrain(owner, Terrain.SWAMP);
        var geometry = new LandscapeGeometry(builder.build());
        var swamp = new SwampLandscape(geometry, new RiverLandscape(geometry));
        var plan = new ShorePlan(210, 210, 400, 400);
        var field = swamp.region(plan);
        int wet = 0;
        int pool = 0;
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                float w = field.at(SwampMaterial.WET, x, y);
                float p = field.at(SwampMaterial.POOLS, x, y);
                if (w > 0) {
                    wet++;
                    assertTrue(Math.abs(x - 306) < 49 && Math.abs(y - 306) < 49);
                }
                if (p > .04) {
                    pool++;
                    assertTrue(w > 0);
                }
            }
        }
        assertTrue(wet > 36 * 36 && wet < 98 * 98);
        assertTrue(pool > 0 && pool < wet / 3);
        assertFalse(swamp.nearSwamp(new WorldBounds(25, 25, 30, 30)));
        assertEquals(Terrain.SWAMP, geometry.terrain(owner));
        assertEquals(Terrain.PLAIN, geometry.terrain(new Cell(8, 9)));
    }

    @Test
    void productionFieldsMatchOverlappingCropsAndNeverCoverActualWater() throws IOException {
        for (int mode = 0; mode < 3; mode++) {
            var geometry = SwampReference.geography(mode);
            var water = new RiverLandscape(geometry);
            var swamp = new SwampLandscape(geometry, water);
            var plan = new ShorePlan(0, 0, 576, 360);
            var full = swamp.region(plan);
            var distance = water.signedDistance(plan);
            compare(full, swamp.region(new ShorePlan(17, 31, 315, 221)));
            compare(full, swamp.region(new ShorePlan(280, 180, 576, 360)));
            // Повторное обращение в обратном порядке не меняет ни одного Float32.
            compare(full, swamp.region(new ShorePlan(280, 180, 576, 360)));
            int dry = 0;
            int wet = 0;
            int pools = 0;
            for (int y = plan.top(); y < plan.bottom(); y++) {
                for (int x = plan.left(); x < plan.right(); x++) {
                    if (distance.applyAsDouble(x, y) >= 0) {
                        wet++;
                        verifyClear(full, x, y);
                    } else if (full.at(SwampMaterial.WET, x, y) > 0) {
                        dry++;
                        pools += full.at(SwampMaterial.POOLS, x, y) > .04 ? 1 : 0;
                    }
                }
            }
            assertTrue(wet > 0 && dry > 1000 && pools > 0);
        }
    }

    private static void verifyClear(SwampField field, int x, int y) {
        for (var material : SwampMaterial.values()) {
            assertEquals(0f, field.at(material, x, y));
        }
    }

    private static void compare(SwampField full, SwampField crop) {
        var plan = crop.plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                for (var material : SwampMaterial.values()) {
                    assertEquals(full.at(material, x, y), crop.at(material, x, y));
                }
            }
        }
    }
}
