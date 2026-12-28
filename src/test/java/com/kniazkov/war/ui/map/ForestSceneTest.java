package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.forest.ForestFootprint;
import com.kniazkov.war.ui.map.vector.forest.ForestPainter;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Лес в реальной композиции GamePanel, а не отдельный испытательный художник. */
class ForestSceneTest {
    @Test
    void fullCompositionMatchesIndependentOnePassAndReverseInAllNineScales() {
        var prepared = MountainSceneTest.prepare(ForestRasterTest.map());
        for (double ratio : ForestRasterTest.SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            int edge = scale.edgeX(16);
            var diff = MeadowRasterFixture.compare(first, full, edge, edge);
            assertEquals(0, diff.changed(), () -> ratio + ": " + diff);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, edge, edge).changed());
        }
    }

    @Test
    void isolatedGrovesAndContinuousGroundDoNotChangeTerrainOrClickUnderCanopy() {
        var open = new Cell(4, 6);
        var basin = new Cell(12, 10);
        var map = new WorldMapBuilder(64).terrain(open, Terrain.FOREST).terrain(basin, Terrain.FOREST)
                .terrain(new Cell(12, 9), Terrain.MOUNTAINS).terrain(new Cell(13, 10), Terrain.MOUNTAINS).build();
        var prepared = MountainSceneTest.prepare(map);
        assertEquals(9, primary(prepared, open));
        assertEquals(7, primary(prepared, basin));
        assertTrue(prepared.scene().figures().stream().anyMatch(f -> f.layer() == FigureLayer.GROUND
                && f.owner().equals(open)));
        assertFalse(prepared.scene().figures().stream().anyMatch(f -> f.layer() == FigureLayer.MEADOW
                && map.terrain(f.owner()) != Terrain.PLAIN));
        assertEquals(6, MovementProfile.of(UnitCatalog.V1, UnitCatalog.V1.spearman())
                .entryCost(map, open).orElseThrow());
        assertEquals(3, MovementProfile.of(UnitCatalog.V1, UnitCatalog.V1.archer()).entryCost(map, open).orElseThrow());
        checkCanopy(prepared, open);
    }

    private static long primary(PreparedRaster prepared, Cell cell) {
        return prepared.scene().figures().stream().filter(f -> f.layer() == FigureLayer.FOREST
                && f.owner().equals(cell) && !ForestFootprint.sapling(f)).count();
    }

    private static void checkCanopy(PreparedRaster prepared, Cell owner) {
        var area = new WorldBounds(0, 0, 16, 16);
        var mask = new BufferedImage(576, 576, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = mask.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(36, 36);
            ForestPainter.draw(g, area, prepared.scene().query(area).stream()
                    .filter(f -> f.owner().equals(owner) && f.layer() == FigureLayer.FOREST).toList());
        } finally {
            g.dispose();
        }
        var actual = MountainSceneTest.renderer(prepared).rasterize(0, 0, new RasterScale(1, 1)).image();
        var camera = new Camera(64, owner);
        camera.fit(576, 360);
        for (int y = 4 * 36; y < 7 * 36; y++) {
            for (int x = 3 * 36; x < 6 * 36; x++) {
                var ground = new Cell(x / 36, y / 36);
                if (!ground.equals(owner) && mask.getRGB(x, y) >>> 24 == 255) {
                    // Непрозрачная крона, а не полупрозрачная тень за клеткой.
                    assertEquals(mask.getRGB(x, y), actual.getRGB(x, y));
                    camera.move(ground);
                    assertEquals(ground, camera.cell(new Point(camera.left() + x, camera.top() + y)).orElseThrow());
                    assertEquals(Terrain.PLAIN, prepared.scene().geometry().terrain(ground));
                    return;
                }
            }
        }
        throw new AssertionError("Ожидается полная крона за границей основания");
    }

    @Test
    void actualCacheEvictionAndSceneReopeningRetainPixelsAndReleaseReservation() {
        var map = ForestRasterTest.map();
        var prepared = MountainSceneTest.prepare(map);
        var renderer = MountainSceneTest.renderer(prepared);
        var scale = new RasterScale(1, 1);
        var key = new RasterKey(prepared.scene(), "forest", scale, 0, 0);
        var other = new RasterKey(prepared.scene(), "forest", scale, 1, 0);
        var plan = renderer.plan(0, 0, scale);
        var otherPlan = renderer.plan(1, 0, scale);
        var cache = new RasterCache(Math.max(plan.pixelBytes(), otherPlan.pixelBytes()));
        var token = cache.reserve(key, plan).orElseThrow();
        int[] first = MeadowRasterFixture.pixels(renderer.rasterize(0, 0, scale).image());
        assertTrue(cache.complete(token, renderer.rasterize(0, 0, scale)));
        var second = cache.reserve(other, otherPlan).orElseThrow();
        assertTrue(cache.complete(second, renderer.rasterize(1, 0, scale)));
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(first, MeadowRasterFixture.pixels(renderer.rasterize(0, 0, scale).image()));
        var reopened = MountainSceneTest.prepare(map);
        assertEquals(prepared.scene().figures(), reopened.scene().figures());
        assertArrayEquals(first, MeadowRasterFixture.pixels(MountainSceneTest.renderer(reopened)
                .rasterize(0, 0, scale).image()));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
        var far = renderer.plan(3, 3, scale);
        assertFalse(prepared.scene().contains(far.area(), FigureLayer.FOREST));
        assertEquals(MeadowGround.scratchBytes(far.padded()), far.scratchBytes());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }
}
