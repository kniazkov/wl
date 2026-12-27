package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HillContourRasterTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void fourBlocksMatchSingleRasterAcrossAllScalesAndMapEdge() {
        var prepared = prepared(terrain());
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var assembled = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(assembled, full, split, split);
            assertEquals(0, difference.seam(), () -> ratio + ": " + difference);
            assertEquals(0, difference.changed(), () -> ratio + ": " + difference);
        }
    }

    @Test
    void reversedBlockRequestMatchesExactPixels() {
        var prepared = prepared(terrain());
        var scale = new RasterScale(1.2349, 1.2349);
        var forward = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
        var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
        assertEquals(0, MeadowRasterFixture.compare(forward, reverse, scale.edgeX(16), scale.edgeY(16)).changed());
    }

    private static LandscapeGeometry terrain() {
        var map = new WorldMapBuilder(64);
        // Край и угол мира, отдельный холм, извилистая гряда и большой массив на стыке блоков.
        map.terrain(new Cell(3, 6), Terrain.HILLS);
        for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 28; x++) {
                if (x + y < 7 || x > 8 + y % 4 && y > 11) {
                    map.terrain(new Cell(x, y), Terrain.HILLS);
                }
            }
        }
        return new LandscapeGeometry(map.build());
    }

    private static PreparedRaster prepared(LandscapeGeometry geometry) {
        var projector = new HillProjector(new HillField(geometry));
        return new PreparedRaster(new VectorScene(geometry, List.of()), (pen, map, area, figures) -> {
            pen.setColor(new Color(0x70A649));
            pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            HillContours.draw(pen, projector.project(projector.plan(area)));
        }, RasterPadding.DEFAULT);
    }

    @Test
    void combinedWorstLegalPaddingFitsOneWorkerBudget() {
        var geometry = terrain();
        var projector = new HillProjector(new HillField(geometry));
        var renderer = new BlockRasterizer(new VectorScene(geometry, List.of()), (g, m, a, f) -> { },
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double ratio : SCALES) {
            budget(projector, renderer, new RasterScale(ratio, ratio));
        }
        budget(projector, renderer, new RasterScale(0.25, 2));
        budget(projector, renderer, new RasterScale(2, 0.25));
    }

    private static void budget(HillProjector projector, BlockRasterizer renderer, RasterScale scale) {
        var raster = renderer.plan(1, 1, scale);
        var projection = projector.plan(raster.area());
        long nodes = (long) projection.width() * projection.height();
        long edges = 2 * nodes - projection.width() - projection.height();
        long expected = 9 * (edges + edges / 2) + 8 * ((2 * nodes + 63) / 64);
        assertEquals(expected, HillContours.scratchBytes(projection));
        long combined = raster.pixelBytes() + MeadowGround.scratchBytes(raster.padded())
                + projection.pixelBytes() + HillContours.scratchBytes(projection);
        assertTrue(combined <= RasterCache.DEFAULT_BUDGET, "Один рабочий блок: " + combined);
    }
}
