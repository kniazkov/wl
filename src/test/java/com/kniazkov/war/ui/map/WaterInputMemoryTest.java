package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterPlan;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourStripPlan;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import com.kniazkov.war.ui.map.vector.water.ShoreMaterials;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Рабочие поля берега не удерживаются вместе с прежними рельефами и лесом. */
class WaterInputMemoryTest {
    @Test
    void actualRasterPlansAll81AnisotropicMaxPaddingFitSequentialBudget() {
        var map = new WorldMapBuilder(64).terrain(new Cell(18, 18), Terrain.WATER)
                .terrain(new Cell(17, 18), Terrain.FOREST)
                .terrain(new Cell(18, 17), Terrain.HILLS)
                .terrain(new Cell(18, 19), Terrain.MOUNTAINS).build();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : ForestRasterTest.SCALES) {
            for (double y : ForestRasterTest.SCALES) {
                var raster = renderer.plan(1, 1, new RasterScale(x, y));
                var shore = ShorePlan.forArea(raster.area());
                var contour = new ContourStripPlan(new ContourRegion(shore.left(), shore.top(),
                        shore.width(), shore.height()));
                long water = ShoreMaterials.scratchBytes(shore) + contour.scratchBytes();
                long combined = Math.max(water, raster.scratchBytes());
                var plan = new RasterPlan(raster.interior(), raster.padded(), raster.area(), combined);
                assertTrue(plan.pixelBytes() <= RasterCache.DEFAULT_BUDGET, "Резерв: " + plan.pixelBytes());
                assertTrue(shore.width() <= ShorePlan.MAX_SIDE);
                assertTrue(shore.height() <= ShorePlan.MAX_SIDE);
                assertEquals(16L * shore.width() * shore.height(), shore.resultBytes());
            }
        }
        // Максимальный план допускает также будущий конечный запас деталей.
        var max = new ShorePlan(0, 0, ShorePlan.MAX_SIDE, ShorePlan.MAX_SIDE);
        assertTrue(max.scratchBytes() < 50L * 1024 * 1024);
        assertTrue(Shoreline.scratchBytes(max) < 60L * 1024 * 1024);
        assertEquals(24L * max.width() * max.height(), ShoreMaterials.scratchBytes(max));
    }
}
