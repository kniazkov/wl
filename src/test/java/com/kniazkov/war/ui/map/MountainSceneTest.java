package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import com.kniazkov.war.ui.map.vector.mountain.MountainRenderer;
import com.kniazkov.war.ui.map.vector.mountain.MountainTerrain;
import java.awt.Point;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальная композиция всех принятых слоёв, включая узкие проходы и соседние вершины. */
class MountainSceneTest {
    private static final List<Double> SCALES = List.of(.25, .5, .75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void actualSceneFourBlocksAndOnePassAgreeAtEveryScaleAndReverse() {
        var prepared = prepare(map(64));
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var whole = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var difference = MeadowRasterFixture.compare(first, whole, scale.edgeX(16), scale.edgeY(16));
            assertEquals(0, difference.changed(), () -> ratio + ": " + difference);
        }
        var scale = new RasterScale(1.2349, 1.2349);
        var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
        var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
        assertEquals(0, MeadowRasterFixture.compare(first, reverse, scale.edgeX(16), scale.edgeY(16)).changed());
    }

    @Test
    void actualRoadAndRoadlessPassRemainConnectedAcrossTheBlockBoundary() {
        var image = MeadowRasterFixture.assemble(prepare(map(64)), 0, 0, new RasterScale(1, 1));
        int road = 16 * Camera.TILE + 18;
        int pass = 18 * Camera.TILE + 18;
        for (int x = 13 * Camera.TILE + 18; x <= 19 * Camera.TILE + 18; x++) {
            assertEquals(0xffffda92, image.getRGB(x, road), "Дорога через перевал x=" + x);
            int color = image.getRGB(x, pass);
            // В центральной полосе сохраняется зелёный грунт, не серая
            // горная грань. Ни одна клетка горы не превращается в проход.
            int red = color >> 16 & 255;
            int green = color >> 8 & 255;
            int blue = color & 255;
            assertTrue(green > red && green > blue, "Горловина без дороги x=" + x);
        }
    }

    @Test
    void bothReliefPhasesAreBudgetedButNeverRetainedTogether() {
        var map = map(256);
        var prepared = prepare(map);
        var renderer = renderer(prepared);
        var hills = new HillProjector(new HillField(prepared.scene().geometry()));
        var mountains = new MountainRenderer(new MountainTerrain(prepared.scene().geometry(), RoadSegment.on(map)));
        for (double ratio : SCALES) {
            var raster = renderer.plan(0, 0, new RasterScale(ratio, ratio));
            var hill = hills.plan(raster.area());
            var rock = mountains.plan(raster.area());
            assertTrue(hills.mayShade(hill));
            assertTrue(mountains.mayDraw(rock));
            long expected = MeadowGround.scratchBytes(raster.padded()) + Math.max(
                    hill.pixelBytes() + HillContours.scratchBytes(hill), mountains.scratchBytes(rock));
            assertEquals(expected, raster.scratchBytes());
            assertTrue(raster.pixelBytes() <= RasterCache.DEFAULT_BUDGET);
        }
        var far = renderer.plan(7, 7, new RasterScale(1, 1));
        assertFalse(mountains.mayDraw(mountains.plan(far.area())));
        assertEquals(MeadowGround.scratchBytes(far.padded()), far.scratchBytes());
    }

    @Test
    void cacheEvictionAndCancellationRetainExactPixelsAndBudget() {
        var prepared = prepare(map(64));
        var renderer = renderer(prepared);
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(prepared.scene(), "mountains", scale, 0, 0);
        var other = new RasterKey(prepared.scene(), "mountains", scale, 1, 0);
        var plan = renderer.plan(0, 0, scale);
        var otherPlan = renderer.plan(1, 0, scale);
        // Река на соседнем блоке может потребовать больший отдельный резерв.
        long budget = Math.max(plan.pixelBytes(), otherPlan.pixelBytes());
        long retained = 4L * plan.interior().width() * plan.interior().height();
        assertTrue(budget <= RasterCache.DEFAULT_BUDGET);
        assertTrue(otherPlan.pixelBytes() + retained > budget);
        var cache = new RasterCache(budget);
        int[] pixels = render(cache, renderer, key);
        render(cache, renderer, other);
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(pixels, render(cache, renderer, key));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void terrainAndCameraStillUseGroundCoordinatesUnderProjectedCliffs() {
        var map = map(64);
        var prepared = prepare(map);
        assertTrue(prepared.scene().figures().stream().anyMatch(f -> f.layer() == FigureLayer.GROUND
                && map.terrain(f.owner()) == Terrain.MOUNTAINS));
        assertFalse(prepared.scene().figures().stream().anyMatch(f -> f.layer() == FigureLayer.MEADOW
                && map.terrain(f.owner()) != Terrain.PLAIN));
        var rock = new Cell(14, 13);
        var camera = new Camera(map.size(), rock);
        camera.fit(576, 360);
        var point = new Point(camera.left() + rock.x() * Camera.TILE + 18,
                camera.top() + rock.y() * Camera.TILE + 18);
        var image = renderer(prepared).rasterize(0, 0, new RasterScale(1, 1)).image();
        checkOverhang(map, camera, image);
        camera.move(rock);
        assertEquals(rock, camera.cell(point).orElseThrow());
        assertEquals(Terrain.MOUNTAINS, map.terrain(rock));
        assertTrue(MovementProfile.LAND.entryCost(map, rock).isEmpty());
        assertEquals(2, MovementProfile.FLIGHT.entryCost(map, rock).orElseThrow());
        assertEquals(1, MovementProfile.LAND.entryCost(map, new Cell(16, 16)).orElseThrow());
        assertEquals(4, MovementProfile.LAND.entryCost(map, new Cell(16, 18)).orElseThrow());
    }

    private static void checkOverhang(WorldMap map, Camera camera, java.awt.image.BufferedImage image) {
        // Ищем фактически окрашенный серый склон над исходной равниной
        // вокруг одиночной вершины (4,6), а не заранее предполагаем его координаты.
        for (int y = 4 * Camera.TILE; y < 8 * Camera.TILE; y++) {
            for (int x = 3 * Camera.TILE; x < 6 * Camera.TILE; x++) {
                var ground = new Cell(x / Camera.TILE, y / Camera.TILE);
                int color = image.getRGB(x, y);
                if (map.terrain(ground) == Terrain.PLAIN
                        && (color == 0xff343942 || color == 0xff707276 || color == 0xffa4a199)) {
                    camera.move(ground);
                    assertEquals(ground, camera.cell(new Point(camera.left() + x, camera.top() + y)).orElseThrow());
                    assertEquals(2, MovementProfile.LAND.entryCost(map, ground).orElseThrow());
                    return;
                }
            }
        }
        throw new AssertionError("Ожидается видимый выступ скалы над равниной");
    }

    private static int[] render(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var token = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        return MeadowRasterFixture.pixels(block.image());
    }

    static PreparedRaster prepare(WorldMap map) {
        return ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
    }

    static BlockRasterizer renderer(PreparedRaster prepared) {
        return new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
    }

    static WorldMap map(int size) {
        var map = new WorldMapBuilder(size);
        for (int y = 12; y < 21; y++) {
            for (int x = 12; x < 21; x++) {
                if (y != 16 && y != 18) {
                    map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                } else if (y == 18) {
                    map.terrain(new Cell(x, y), Terrain.HILLS);
                }
            }
        }
        for (int x = 11; x <= 21; x++) {
            map.road(new Cell(x, 16));
        }
        return map.terrain(new Cell(0, 0), Terrain.MOUNTAINS).terrain(new Cell(4, 6), Terrain.MOUNTAINS)
                .terrain(new Cell(11, 14), Terrain.HILLS).terrain(new Cell(11, 15), Terrain.FOREST)
                .terrain(new Cell(21, 16), Terrain.RIVER).bridge(new Cell(21, 16))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(10, 12)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(21, 18))).build();
    }
}
