package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MeadowGroundTest {
    @Test
    void deterministicCompactWorldDescriptionAndSharedSamples() {
        for (int size : List.of(64, 128, 256)) {
            var geometry = new LandscapeGeometry(new WorldMapBuilder(size).build());
            var first = MeadowGround.figures(geometry);
            var second = MeadowGround.figures(new LandscapeGeometry(new WorldMapBuilder(size).build()));
            assertEquals(first, second);
            double density = (double) first.size() / (size * size);
            assertTrue(density > 1.35 && density < 1.7, () -> "Плотность " + density);
            assertEquals(192, MeadowGround.sampleCount());
            assertTrue(first.stream().allMatch(figure -> figure.sample() < MeadowGround.sampleCount()));
            assertTrue(first.stream().anyMatch(figure -> figure.bounds().left() < figure.owner().x() - 2));
        }
    }

    @Test
    void fourBlockSeamMatchesIndependentOnePassAtAllScales() {
        var map = new WorldMapBuilder(64).build();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, List.of()));
        for (double ratio : List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0)) {
            var scale = new RasterScale(ratio, ratio);
            var assembled = MeadowRasterFixture.assemble(prepared, 1, 1, scale);
            var reference = MeadowRasterFixture.onePass(prepared, 1, 1, scale);
            int split = scale.edgeX(32) - scale.edgeX(16);
            var diff = MeadowRasterFixture.compare(assembled, reference, split, split);
            assertEquals(0, diff.seam(), () -> ratio + ": " + diff);
            assertEquals(0, diff.changed(), () -> ratio + ": " + diff);
        }
    }

    @Test
    void grassMixedMapAcrossFourBlocksMatchesOnePass() {
        var map = new WorldMapBuilder(64)
                .terrain(new Cell(31, 32), Terrain.FOREST)
                .terrain(new Cell(32, 31), Terrain.HILLS)
                .terrain(new Cell(32, 32), Terrain.RIVER).bridge(new Cell(32, 32))
                .road(new Cell(31, 32)).road(new Cell(33, 32))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(30, 30)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(34, 32))).build();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, RoadSegment.on(map)));
        for (double ratio : List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0)) {
            var scale = new RasterScale(ratio, ratio);
            var assembled = MeadowRasterFixture.assemble(prepared, 1, 1, scale);
            var reference = MeadowRasterFixture.onePass(prepared, 1, 1, scale);
            int split = scale.edgeX(32) - scale.edgeX(16);
            var diff = MeadowRasterFixture.compare(assembled, reference, split, split);
            assertEquals(0, diff.changed(), () -> ratio + ": " + diff);
            var reversed = MeadowRasterFixture.assemble(prepared, 1, 1, scale, true);
            assertEquals(0, MeadowRasterFixture.compare(assembled, reversed, split, split).changed());
        }
    }

    @Test
    void mixedTerrainKeepsRoadBridgeAndNonplainPriority() {
        var builder = new WorldMapBuilder(64)
                .terrain(new Cell(6, 10), Terrain.FOREST)
                .terrain(new Cell(11, 10), Terrain.HILLS)
                .terrain(new Cell(12, 10), Terrain.MOUNTAINS)
                .terrain(new Cell(15, 10), Terrain.SWAMP)
                .terrain(new Cell(8, 8), Terrain.RIVER).bridge(new Cell(8, 8))
                .road(new Cell(7, 8)).road(new Cell(9, 8))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(3, 3)));
        var map = builder.build();
        var classic = new ClassicBackground(map, RoadSegment.on(map));
        var prepared = ClassicScene.prepare(classic);
        var rasterizer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var image = rasterizer.rasterize(0, 0, new RasterScale(1, 1)).image();
        var direct = new Tiles();
        verifySwamp(classic, direct, image, new Cell(15, 10));
        assertEquals(new Color(0xFFDA92).getRGB(), image.getRGB(8 * 36 + 18, 8 * 36 + 18));
        assertTrue(prepared.scene().figures().stream().noneMatch(figure ->
                figure.layer() == FigureLayer.MEADOW && map.terrain(figure.owner()) != Terrain.PLAIN));
        // Лес также перенесён, но его классическая плитка сохранена в старом фоне.
        var forest = new Cell(6, 10);
        var oldForest = direct.tile(Terrain.FOREST, forest.x(), forest.y());
        assertFalse(java.util.Arrays.equals(oldForest.getRGB(0, 0, 36, 36, null, 0, 36),
                image.getRGB(forest.x() * 36, forest.y() * 36, 36, 36, null, 0, 36)));
        // Скалы в новом режиме не являются классической плиткой.
        var rock = new Cell(12, 10);
        var oldRock = direct.tile(Terrain.MOUNTAINS, rock.x(), rock.y());
        assertFalse(java.util.Arrays.equals(oldRock.getRGB(0, 0, 36, 36, null, 0, 36),
                image.getRGB(rock.x() * 36, rock.y() * 36, 36, 36, null, 0, 36)));
        var hill = new Cell(11, 10);
        var tile = direct.tile(Terrain.HILLS, hill.x(), hill.y());
        assertFalse(java.util.Arrays.equals(tile.getRGB(0, 0, 36, 36, null, 0, 36),
                image.getRGB(hill.x() * 36, hill.y() * 36, 36, 36, null, 0, 36)));
    }

    private static void verifySwamp(ClassicBackground classic, Tiles direct, BufferedImage image, Cell cell) {
        var tile = direct.tile(Terrain.SWAMP, cell.x(), cell.y());
        var old = new BufferedImage(36, 36, BufferedImage.TYPE_INT_RGB);
        var pen = old.createGraphics();
        try {
            pen.translate(-36 * cell.x(), -36 * cell.y());
            classic.draw(pen, new Rectangle(cell.x(), cell.y(), 1, 1));
        } finally {
            pen.dispose();
        }
        int[] legacy = tile.getRGB(0, 0, 36, 36, null, 0, 36);
        assertArrayEquals(legacy, old.getRGB(0, 0, 36, 36, null, 0, 36));
        int[] modern = image.getRGB(cell.x() * 36, cell.y() * 36, 36, 36, null, 0, 36);
        assertFalse(java.util.Arrays.equals(legacy, modern));
        long green = java.util.Arrays.stream(modern).filter(rgb -> (rgb >>> 8 & 255) > (rgb >>> 16 & 255)).count();
        assertTrue(green > 36 * 36 * .6, "Болото сохраняет зелёную основу луга");
    }

    @Test
    void edgeAndEvictionPreservePixelsAndReleaseWorkingBuffers() {
        var map = new WorldMapBuilder(64).build();
        var prepared = ClassicScene.prepare(new ClassicBackground(map, List.of()));
        var scale = new RasterScale(1, 1);
        var edge = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
        var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
        assertEquals(0, MeadowRasterFixture.compare(edge, full, 576, 576).changed());
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        var key = new RasterKey(prepared.scene(), "meadow", scale, 0, 0);
        var other = new RasterKey(prepared.scene(), "meadow", scale, 1, 0);
        var plan = renderer.plan(0, 0, scale);
        long paddedBytes = 4L * plan.padded().width() * plan.padded().height();
        assertEquals(paddedBytes, plan.scratchBytes());
        assertEquals(4L * plan.interior().width() * plan.interior().height() + 2 * paddedBytes,
                plan.pixelBytes());
        var tooSmall = new RasterCache(plan.pixelBytes() - 1);
        assertTrue(tooSmall.reserve(key, plan).isEmpty());
        assertEquals(0, tooSmall.usedBytes());
        var cache = new RasterCache(plan.pixelBytes());
        int[] old = raster(cache, renderer, key);
        raster(cache, renderer, other);
        assertTrue(cache.find(key).isEmpty());
        assertArrayEquals(old, raster(cache, renderer, key));
        assertEquals(0, cache.reservedBytes());
        assertTrue(cache.usedBytes() <= cache.budget());
    }

    private static int[] raster(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var token = cache.reserve(key, renderer.plan(key.column(), key.row(), key.scale())).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        return MeadowRasterFixture.pixels(block.image());
    }
}
