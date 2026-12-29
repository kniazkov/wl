package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Численный переход у широкой реки, отдельно от границы блока. */
final class RiverMaterialMouthTest {
    @Test
    void smoothMaterialBasisOnRiverSideOfWideMouthWithoutChangingProtectedGeometry() {
        var geometry = RiverCases.geometry(RiverCases.reference(2));
        var landscape = new RiverLandscapeField(geometry);
        var area = new ShorePlan(160, 270, 260, 310);
        var m = landscape.materials(area);
        var sea = new Shoreline(geometry.topology().geography()).sample(area);
        var p = m.field().sample(205, 287);
        var next = m.field().sample(205, 288);
        assertTrue(Math.abs(p.inland() - next.inland()) > .2);
        var blended = RiverMouthBlend.point(geometry.topology(), p, sea.distance(205, 287), 205, 287);
        assertTrue(Math.abs(blended.inland() - next.inland()) < .1);
        assertEquals(p, m.field().sample(205, 287));
        assertEquals(next, m.field().sample(205, 288));
        assertTrue(Math.abs(m.value(RiverMaterial.GLOSS, 205, 287)
                - m.value(RiverMaterial.GLOSS, 205, 288)) < .2);
        compareBank(m);
    }

    private static void compareBank(RiverMaterials m) {
        var dry = m.field().sample(180, 287);
        assertTrue(dry.distance() < 0);
        for (var material : RiverMaterial.values()) {
            if (material.waterOnly()) {
                assertEquals(0, m.value(material, 180, 287));
            }
        }
        assertTrue(Math.abs(m.value(RiverMaterial.BANK, 180, 287)
                - m.value(RiverMaterial.BANK, 180, 288)) < .12);
    }

    @Test
    void onlyActualMouthGetsSmoothFractionAndNoPhaseOutsideCell() {
        var graph = RiverCases.geometry(RiverCases.reference(2)).topology();
        assertTrue(graph.river(new Cell(5, 7)));
        assertEquals(0, RiverMouthBlend.fraction(graph, 205, 275));
        double previous = 0;
        for (int y = 276; y < 288; y++) {
            double value = RiverMouthBlend.fraction(graph, 205, y);
            assertTrue(value >= previous);
            previous = value;
        }
        assertTrue(previous > .97);
        assertEquals(0, RiverMouthBlend.fraction(graph, 205, 288));
        assertEquals(0, RiverMouthBlend.fraction(graph, 11 * 36 + 18, 1 * 36 + 18));
    }
}
