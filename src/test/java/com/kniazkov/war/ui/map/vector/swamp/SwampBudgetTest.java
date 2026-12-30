package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.SwampRasterProbe;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Численная область и общий индекс должны помещаться в существующий байтовый LRU. */
final class SwampBudgetTest {
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void all729WorstPlansAndSharedIndexesFit() {
        for (int size : new int[]{64, 128, 256}) {
            for (int mode = 0; mode < 3; mode++) {
                var geometry = geography(size, mode);
                var water = new RiverLandscape(geometry);
                var swamp = new SwampLandscape(geometry, water);
                var renderer = new BlockRasterizer(new VectorScene(geometry, List.of()), new SwampRasterProbe(swamp),
                        new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
                for (double x : SCALES) {
                    for (double y : SCALES) {
                        var plan = renderer.plan(size / 32, size / 32, new RasterScale(x, y));
                        assertTrue(plan.scratchBytes() > 0);
                        assertTrue(plan.pixelBytes() + swamp.bytes() + water.bytes() <= RasterCache.DEFAULT_BUDGET,
                                "Резерв " + size + " " + mode + " " + x + " " + y);
                    }
                }
            }
        }
    }

    private static LandscapeGeometry geography(int size, int mode) {
        var builder = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                var terrain = switch (mode) {
                    case 0 -> Terrain.SWAMP;
                    case 1 -> (x + y) % 2 == 0 ? Terrain.SWAMP : Terrain.WATER;
                    default -> x % 4 == 0 ? Terrain.RIVER : x % 4 == 1 ? Terrain.WATER : Terrain.SWAMP;
                };
                builder.terrain(new Cell(x, y), terrain);
            }
        }
        return new LandscapeGeometry(builder.build());
    }
}
