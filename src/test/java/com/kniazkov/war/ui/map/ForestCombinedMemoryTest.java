package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.forest.ForestPlanting;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Резерв будущей последовательной композиции без изменения ClassicScene. */
class ForestCombinedMemoryTest {
    @Test
    void actualMixedSceneAll81AnisotropicMaxPaddingPlansFitExistingBudget() {
        var map = ForestRasterTest.map();
        var background = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var geometry = background.scene().geometry();
        var figures = new ArrayList<>(background.scene().figures());
        figures.addAll(ForestPlanting.figures(geometry, RoadSegment.on(map)));
        var scene = new VectorScene(geometry, figures);
        var renderer = new BlockRasterizer(scene, new Sequential(background.painter()),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : ForestRasterTest.SCALES) {
            for (double y : ForestRasterTest.SCALES) {
                var plan = renderer.plan(1, 1, new RasterScale(x, y));
                long base = background.painter().scratchBytes(plan.padded(), plan.area());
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

    private record Sequential(ScenePainter background) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            background.draw(pen, geometry, area, figures);
            ForestPainter.draw(pen, area, figures);
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return Math.max(background.scratchBytes(padded, area), ForestPainter.scratchBytes(padded));
        }
    }
}
