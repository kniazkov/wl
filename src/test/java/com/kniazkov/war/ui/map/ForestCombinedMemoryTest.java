package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.mountain.MountainTerrain;
import com.kniazkov.war.ui.map.vector.mountain.MountainRenderer;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Резерв реальной последовательной композиции ClassicScene. */
class ForestCombinedMemoryTest {
    @Test
    void actualMixedSceneAll81AnisotropicMaxPaddingPlansFitExistingBudget() {
        var map = ForestRasterTest.map();
        var background = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var geometry = background.scene().geometry();
        var scene = background.scene();
        var hills = new HillProjector(new HillField(geometry));
        var mountains = new MountainRenderer(new MountainTerrain(geometry, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(scene, background.painter(),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : ForestRasterTest.SCALES) {
            for (double y : ForestRasterTest.SCALES) {
                var plan = renderer.plan(1, 1, new RasterScale(x, y));
                var hill = hills.plan(plan.area());
                var rock = mountains.plan(plan.area());
                long hillBytes = hills.mayShade(hill) ? hill.pixelBytes() + HillContours.scratchBytes(hill) : 0;
                long rockBytes = mountains.mayDraw(rock) ? mountains.scratchBytes(rock) : 0;
                long base = MeadowGround.scratchBytes(plan.padded()) + Math.max(hillBytes, rockBytes);
                assertTrue(scene.contains(plan.area(), FigureLayer.FOREST));
                assertEquals(MeadowGround.scratchBytes(plan.padded()) + 728, ForestPainter.scratchBytes(plan.padded()));
                // Прежний резерв включает такой же массив краски грунта;
                // лес добавляет только короткий путь, не удерживая массивы других фаз.
                assertEquals(Math.max(base, ForestPainter.scratchBytes(plan.padded())), plan.scratchBytes());
                assertTrue(plan.pixelBytes() <= RasterCache.DEFAULT_BUDGET, "Резерв: " + plan.pixelBytes());
            }
        }
        var block = renderer.rasterize(1, 1, new RasterScale(1, 1));
        assertEquals(576, block.image().getWidth());
    }

}
