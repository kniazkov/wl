package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.swamp.SwampLandscape;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Все 729 максимальных планов реального фона с общими индексами, без дублирования воды. */
final class SwampSceneBudgetTest {
    @Test
    void actualDenseAndMixedPlansFit128MiBWithSharedNoiseAndWater() {
        for (int size : new int[]{64, 128, 256}) {
            for (int mode = 0; mode < 3; mode++) {
                check(size, mode);
            }
        }
    }

    private static void check(int size, int mode) {
        var map = world(size, mode);
        var p = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(p.scene(), p.painter(),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        var water = new RiverLandscape(p.scene().geometry());
        var swamp = new SwampLandscape(p.scene().geometry(), water);
        long shared = ((ClassicScene) p.painter()).waterAndSwampBytes();
        assertEquals(water.bytes() + swamp.bytes(), shared);
        for (double x : ForestRasterTest.SCALES) {
            for (double y : ForestRasterTest.SCALES) {
                var plan = renderer.plan(size / 32, size / 32, new RasterScale(x, y));
                assertTrue(swamp.scratchBytes(plan.area()) > 0);
                assertTrue(plan.scratchBytes() >= swamp.scratchBytes(plan.area()));
                assertTrue(plan.pixelBytes() + shared <= RasterCache.DEFAULT_BUDGET,
                        "Резерв " + size + " " + mode + " " + x + " " + y + ": " + (plan.pixelBytes() + shared));
            }
        }
    }

    static WorldMap world(int size, int mode) {
        var b = new WorldMapBuilder(size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                var terrain = terrain(x, y, mode);
                b.terrain(new Cell(x, y), terrain);
            }
        }
        return b.build();
    }
    private static Terrain terrain(int x, int y, int mode) {
        return switch (mode) {
            case 0 -> Terrain.SWAMP;
            case 1 -> (x + y) % 2 == 0 ? Terrain.SWAMP : Terrain.WATER;
            default -> mixed(x);
        };
    }

    private static Terrain mixed(int x) {
        return switch (x % 6) {
            case 0 -> Terrain.RIVER;
            case 1 -> Terrain.WATER;
            case 2 -> Terrain.MOUNTAINS;
            case 3 -> Terrain.FOREST;
            case 4 -> Terrain.HILLS;
            default -> Terrain.SWAMP;
        };
    }

}
