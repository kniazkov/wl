package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.water.ShoreMaterials;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Поля подтверждены на трёх фактических географиях, включая береговые переходы. */
final class RiverMaterialsScenesTest {
    @Test
    void allScenesHaveDepthShadowsAndExactRemoteSeaWithoutDryWater() {
        for (int mode = 0; mode < 3; mode++) {
            var geography = RiverCases.geometry(RiverCases.reference(mode));
            var landscape = new RiverLandscapeField(geography);
            var plan = new ShorePlan(0, 0, 577, 361);
            var region = landscape.materials(plan);
            var sea = new Shoreline(new WaterTopology(geography.topology().geography())).materials(plan);
            int[] visible = new int[RiverMaterial.values().length];
            for (int y = 0; y < 360; y += 3) {
                for (int x = 0; x < 576; x += 3) {
                    verifyPoint(region, sea, x, y, visible);
                }
            }
            for (int count : visible) {
                assertTrue(count > 0);
            }
            verifyCenters(region, geography.topology());
        }
    }

    private static void verifyPoint(RiverMaterials region, ShoreMaterials sea, int x, int y, int[] visible) {
        var p = region.field().sample(x, y);
        for (var m : RiverMaterial.values()) {
            float value = region.value(m, x, y);
            assertTrue(Float.isFinite(value));
            assertTrue(value >= 0);
            if (value > 0) {
                visible[m.ordinal()]++;
            }
            if (p.distance() < 0 && m.waterOnly()) {
                assertEquals(0, value);
            }
            if (p.channel().distance() <= -24 && p.inland() == 0) {
                assertEquals(m.sea() == null ? 0 : sea.value(m.sea(), x, y), value);
            }
        }
    }

    private static void verifyCenters(RiverMaterials materials, RiverTopology topology) {
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 16; x++) {
                var cell = new Cell(x, y);
                if (topology.geography().terrain(cell) == Terrain.RIVER) {
                    assertTrue(materials.field().sample(x * 36 + 18, y * 36 + 18).wet());
                    assertTrue(materials.value(RiverMaterial.DEPTH, x * 36 + 18, y * 36 + 18) > 0);
                }
            }
        }
    }

    @Test
    void transitionHasExactSeaAndRiverEndpointsAndSmoothMonotoneInterior() {
        assertEquals(0, RiverMaterials.transition(-40));
        assertEquals(0, RiverMaterials.transition(-24));
        assertEquals(1, RiverMaterials.transition(-12));
        assertEquals(1, RiverMaterials.transition(5));
        assertEquals(.5, RiverMaterials.transition(-18));
        double previous = 0;
        for (int i = 0; i <= 120; i++) {
            double current = RiverMaterials.transition(-24 + i / 10.0);
            assertTrue(current >= previous);
            previous = current;
        }
        assertTrue(RiverMaterials.transition(-24 + .001) < 1e-6);
        assertTrue(1 - RiverMaterials.transition(-12 - .001) < 1e-6);
    }
}
