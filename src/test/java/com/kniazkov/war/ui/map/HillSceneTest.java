package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.river.RiverLandscape;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.awt.Point;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HillSceneTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void actualSceneEdgeBroadRidgeAndSingleHillMatchOnePass() {
        var map = map();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var assembled = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var difference = MeadowRasterFixture.compare(assembled, full, scale.edgeX(16), scale.edgeY(16));
            assertEquals(0, difference.changed(), () -> ratio + ": " + difference);
        }
        var scale = new RasterScale(1.2349, 1.2349);
        assertEquals(0, MeadowRasterFixture.compare(MeadowRasterFixture.assemble(prepared, 0, 0, scale),
                MeadowRasterFixture.assemble(prepared, 0, 0, scale, true), scale.edgeX(16), scale.edgeY(16)).changed());
    }

    @Test
    void reservedWorkingBytesIncludeTheSameLogicalPlanAndEvictionIsExact() {
        var map = map();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var projector = new HillProjector(new HillField(prepared.scene().geometry()));
        var water = new RiverLandscape(prepared.scene().geometry());
        for (double ratio : SCALES) {
            var raster = renderer.plan(0, 0, new RasterScale(ratio, ratio));
            var projection = projector.plan(raster.area());
            long hill = MeadowGround.scratchBytes(raster.padded()) + projection.pixelBytes()
                    + HillContours.scratchBytes(projection);
            long forest = prepared.scene().contains(raster.area(), FigureLayer.FOREST)
                    ? ForestPainter.scratchBytes(raster.padded()) : 0;
            // Мост оставляет реку в сцене; её рабочий резерв нужен отдельно от рельефа.
            assertTrue(water.nearWater(raster.area()));
            long river = water.scratchBytes(raster.padded(), raster.area());
            assertTrue(river > 0);
            assertEquals(Math.max(hill, Math.max(forest, river)), raster.scratchBytes());
            assertTrue(2 * raster.pixelBytes() <= RasterCache.DEFAULT_BUDGET);
        }
        var far = renderer.plan(3, 3, new RasterScale(1, 1));
        var flat = projector.plan(far.area());
        assertTrue(!projector.mayShade(flat));
        assertEquals(MeadowGround.scratchBytes(far.padded()), far.scratchBytes());
        var projection = projector.project(flat);
        for (int y = flat.top(); y < flat.bottom(); y++) {
            for (int x = flat.left(); x < flat.right(); x++) {
                assertEquals(0, projection.shade(x, y));
            }
        }
        eviction(renderer, new RasterKey(prepared.scene(), "hills", new RasterScale(1, 1), 0, 0),
                new RasterKey(prepared.scene(), "hills", new RasterScale(1, 1), 1, 0));
    }

    @Test
    void dryHillWorkingBytesRemainExact() {
        var map = map(false);
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var projector = new HillProjector(new HillField(prepared.scene().geometry()));
        for (double ratio : SCALES) {
            var raster = renderer.plan(0, 0, new RasterScale(ratio, ratio));
            var projection = projector.plan(raster.area());
            assertEquals(MeadowGround.scratchBytes(raster.padded()) + projection.pixelBytes()
                    + HillContours.scratchBytes(projection), raster.scratchBytes());
            assertTrue(2 * raster.pixelBytes() <= RasterCache.DEFAULT_BUDGET);
        }
    }

    private static void eviction(BlockRasterizer renderer, RasterKey key, RasterKey other) {
        var plan = renderer.plan(key.column(), key.row(), key.scale());
        var tooSmall = new RasterCache(plan.pixelBytes() - 1);
        assertTrue(tooSmall.reserve(key, plan).isEmpty());
        var cache = new RasterCache(plan.pixelBytes());
        int[] first = render(cache, renderer, key);
        render(cache, renderer, other);
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(first, render(cache, renderer, key));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
    }

    private static int[] render(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var token = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        return MeadowRasterFixture.pixels(block.image());
    }

    @Test
    void hillMaterialHasNoLargeGroupsAndRenderingDoesNotMoveClickCoordinates() {
        var map = map();
        var classic = new ClassicBackground(map, RoadSegment.on(map));
        var prepared = ClassicScene.prepare(classic);
        var figures = prepared.scene().figures();
        assertTrue(figures.stream().anyMatch(f -> f.layer() == FigureLayer.GROUND
                && map.terrain(f.owner()) == Terrain.HILLS));
        assertTrue(figures.stream().noneMatch(f -> f.layer() == FigureLayer.MEADOW
                && map.terrain(f.owner()) == Terrain.HILLS));
        var cell = new Cell(3, 6);
        var camera = new Camera(map.size(), cell);
        camera.fit(576, 360);
        var p = new Point(camera.left() + cell.x() * Camera.TILE + 18,
                camera.top() + cell.y() * Camera.TILE + 18);
        assertEquals(cell, camera.cell(p).orElseThrow());
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        renderer.rasterize(0, 0, new RasterScale(1, 1));
        assertEquals(cell, camera.cell(p).orElseThrow());
        assertEquals(Terrain.HILLS, map.terrain(cell));
    }

    private static WorldMap map() {
        return map(true);
    }

    private static WorldMap map(boolean river) {
        var map = new WorldMapBuilder(64);
        map.terrain(new Cell(3, 6), Terrain.HILLS);
        for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 28; x++) {
                if (x + y < 7 || x > 8 + y % 4 && y > 11) {
                    map.terrain(new Cell(x, y), Terrain.HILLS);
                }
            }
        }
        map.terrain(new Cell(15, 15), Terrain.FOREST);
        if (river) {
            map.terrain(new Cell(16, 16), Terrain.RIVER).bridge(new Cell(16, 16));
        } else {
            map.terrain(new Cell(16, 16), Terrain.PLAIN);
        }
        return map.road(new Cell(16, 15)).road(new Cell(16, 17))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(13, 13))).build();
    }
}
