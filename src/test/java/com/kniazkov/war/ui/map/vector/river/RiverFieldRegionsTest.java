package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Целая область и четыре независимых блока сравниваются в мировых координатах. */
final class RiverFieldRegionsTest {
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void exactSamplesAcrossRealSeamAllScalesAndReverseOrder() {
        var b = RiverCases.mixed();
        RiverCases.river(b, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        b.terrain(new Cell(15, 17), Terrain.WATER);
        var field = new RiverLandscapeField(RiverCases.geometry(b.build()));
        for (double ratio : SCALES) {
            compare(field, new RasterScale(ratio, ratio));
        }
    }

    private static void compare(RiverLandscapeField field, RasterScale scale) {
        int cell = 16 * 36;
        int margin = 56;
        var plan = new ShorePlan(cell - margin, cell - margin, cell + margin, cell + margin);
        var whole = field.region(plan);
        for (int j = 1; j >= 0; j--) {
            for (int i = 1; i >= 0; i--) {
                var part = new ShorePlan(cell + (i - 1) * margin, cell + (j - 1) * margin,
                        cell + i * margin, cell + j * margin);
                compareRegion(whole, field.region(part), scale);
            }
        }
    }

    private static void compareRegion(RiverField whole, RiverField part, RasterScale scale) {
        var p = part.plan();
        for (int y = p.top(); y < p.bottom(); y++) {
            for (int x = p.left(); x < p.right(); x++) {
                // Проверяем также физическую сетку: выбираем ближайший мировой отсчёт.
                int u = Math.clamp((int) Math.round(Math.round(x * scale.x()) / scale.x()), p.left(), p.right() - 1);
                int v = Math.clamp((int) Math.round(Math.round(y * scale.y()) / scale.y()), p.top(), p.bottom() - 1);
                assertEquals(whole.sample(u, v), part.sample(u, v));
            }
        }
    }
}
