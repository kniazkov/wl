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
import com.kniazkov.war.ui.map.vector.water.ShoreDetailPlan;
import com.kniazkov.war.ui.map.vector.water.ShoreMicroDetails;
import com.kniazkov.war.ui.map.vector.water.ShoreStones;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import com.kniazkov.war.ui.map.vector.water.WaterRenderPlan;
import com.kniazkov.war.ui.map.vector.water.WaterWavePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;
import com.kniazkov.war.ui.map.vector.water.ShoreMaterials;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Рабочие поля берега не удерживаются вместе с прежними рельефами и лесом. */
class WaterInputMemoryTest {
    @Test
    void actualRasterPlansAll81AnisotropicMaxPaddingFitSequentialBudget() {
        for (int size : java.util.List.of(64, 128, 256)) {
            checkWorld(size);
        }
        // Максимальный план допускает также будущий конечный запас деталей.
        var max = new ShorePlan(0, 0, ShorePlan.MAX_SIDE, ShorePlan.MAX_SIDE);
        assertTrue(max.scratchBytes() < 50L * 1024 * 1024);
        assertTrue(Shoreline.scratchBytes(max) < 60L * 1024 * 1024);
        assertEquals(24L * max.width() * max.height(), ShoreMaterials.scratchBytes(max));
    }

    private static void checkWorld(int size) {
        int middle = size / 2;
        var map = new WorldMapBuilder(size).terrain(new Cell(middle + 2, middle + 2), Terrain.WATER)
                .terrain(new Cell(middle + 1, middle + 2), Terrain.FOREST)
                .terrain(new Cell(middle + 2, middle + 1), Terrain.HILLS)
                .terrain(new Cell(middle + 2, middle + 3), Terrain.MOUNTAINS).build();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var micro = new ShoreMicroDetails(new WaterTopology(prepared.scene().geometry()));
        var stones = new ShoreStones(new WaterTopology(prepared.scene().geometry()));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : ForestRasterTest.SCALES) {
            for (double y : ForestRasterTest.SCALES) {
                var raster = renderer.plan(size / 32, size / 32, new RasterScale(x, y));
                var shore = ShorePlan.forArea(raster.area());
                var contour = new ContourStripPlan(new ContourRegion(shore.left(), shore.top(),
                        shore.width(), shore.height()));
                long water = new WaterRenderPlan(shore).scratchBytes();
                assertTrue(water >= 24L * shore.width() * shore.height() + contour.scratchBytes());
                long wave = new WaterWavePlan(shore).scratchBytes();
                long detail = new ShoreDetailPlan(shore).scratchBytes(new RasterScale(x, y));
                assertEquals(detail, micro.scratchBytes(micro.plan(raster.area()), new RasterScale(x, y)));
                long stone = new ShoreDetailPlan(shore).stoneBytes(new RasterScale(x, y));
                assertEquals(stone, stones.scratchBytes(stones.plan(raster.area()), new RasterScale(x, y)));
                assertTrue(raster.scratchBytes() >= Math.max(Math.max(water, wave), Math.max(detail, stone)),
                        "Реальный ClassicScene обязан зарезервировать художника заранее");
                long combined = Math.max(Math.max(Math.max(water, wave), Math.max(detail, stone)),
                        raster.scratchBytes());
                var plan = new RasterPlan(raster.interior(), raster.padded(), raster.area(), combined);
                assertTrue(plan.pixelBytes() <= RasterCache.DEFAULT_BUDGET, "Резерв: " + plan.pixelBytes());
                assertTrue(shore.width() <= ShorePlan.MAX_SIDE);
                assertTrue(shore.height() <= ShorePlan.MAX_SIDE);
                assertEquals(16L * shore.width() * shore.height(), shore.resultBytes());
            }
        }
    }
}
