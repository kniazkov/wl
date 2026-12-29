package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Все материалы совпадают в независимых регионах, включая теневой ореол за стыком. */
final class RiverMaterialsRegionsTest {
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void allNineScalesWholeFourReverseCroppedAcrossConfluenceAndMouth() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var field = new RiverLandscapeField(RiverCases.geometry(builder.build()));
        int at = 16 * 36;
        var plan = new ShorePlan(at - 24, at - 24, at + 24, at + 24);
        var whole = field.materials(plan);
        for (int j = 1; j >= 0; j--) {
            for (int i = 1; i >= 0; i--) {
                var part = new ShorePlan(at + (i - 1) * 24, at + (j - 1) * 24,
                        at + i * 24, at + j * 24);
                compare(whole, field.materials(part));
            }
        }
    }

    private static void compare(RiverMaterials whole, RiverMaterials region) {
        var p = region.field().plan();
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            for (int y = p.top(); y < p.bottom(); y += 2) {
                for (int x = p.left(); x < p.right(); x += 2) {
                    int u = Math.clamp((int) Math.round(Math.round(x * scale.x()) / scale.x()),
                            p.left(), p.right() - 1);
                    int v = Math.clamp((int) Math.round(Math.round(y * scale.y()) / scale.y()),
                            p.top(), p.bottom() - 1);
                    for (var m : RiverMaterial.values()) {
                        assertEquals(whole.value(m, u, v), region.value(m, u, v));
                    }
                }
            }
        }
    }

    @Test
    void workspaceReuseStaleReadersReentryCancelAndReopen() {
        var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.mixed().build()));
        var plan = new ShorePlan(15 * 36, 15 * 36, 15 * 36 + 40, 15 * 36 + 40);
        var region = landscape.materials(plan);
        var workspace = region.workspace();
        var stale = new AtomicReference<ContourSample>();
        for (var m : RiverMaterial.values()) {
            workspace.withMaterial(m, sample -> {
                assertEquals(region.value(m, plan.left(), plan.top()), sample.value(plan.left(), plan.top()));
                assertThrows(IllegalStateException.class, () -> workspace.withMaterial(m, s -> { }));
                stale.set(sample);
            });
            assertThrows(IllegalStateException.class, () -> stale.get().value(plan.left(), plan.top()));
        }
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> workspace.withMaterial(RiverMaterial.CAST, s -> { }));
            assertThrows(CancellationException.class, () -> landscape.materials(plan));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        var reopened = new RiverLandscapeField(RiverCases.geometry(RiverCases.mixed().build())).materials(plan);
        workspace.withMaterial(RiverMaterial.CAST, sample ->
                assertEquals(reopened.value(RiverMaterial.CAST, plan.left(), plan.top()),
                        sample.value(plan.left(), plan.top())));
    }
}
