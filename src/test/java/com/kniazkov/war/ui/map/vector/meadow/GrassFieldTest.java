package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import java.util.List;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.geom.PathIterator;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrassFieldTest {
    @Test
    void sixMutedBandsHaveDeterministicVariableDensityAndBoundedStrokes() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var area = new WorldBounds(16, 16, 32, 26);
        var bins = new int[160];
        int count = 0;
        var colors = new HashSet<Integer>();
        for (var band : GrassBand.values()) {
            colors.add(band.color().getRGB());
            assertTrue(band.color().getAlpha() <= 51);
            var path = GrassField.batch(geometry, area, band);
            var again = GrassField.batch(new LandscapeGeometry(new WorldMapBuilder(64).build()), area, band);
            equalPaths(path.getPathIterator(null), again.getPathIterator(null));
            count += count(path.getPathIterator(null), bins);
        }
        assertEquals(6, colors.size());
        assertTrue(count > 160 * 175 && count < 160 * 260, "Штрихов: " + count);
        assertTrue(Arrays.stream(bins).max().orElseThrow() - Arrays.stream(bins).min().orElseThrow() > 80);
        assertTrue(Arrays.stream(bins).min().orElseThrow() > 100);
    }

    @Test
    void completeBoundsAllowHillTextureButExcludeOtherTerrainRoadBridgeAndAllCastleAliases() {
        var builder = new WorldMapBuilder(64)
                .terrain(new Cell(7, 8), Terrain.FOREST)
                .terrain(new Cell(5, 8), Terrain.HILLS)
                .terrain(new Cell(8, 8), Terrain.RIVER).bridge(new Cell(8, 8))
                .road(new Cell(9, 8)).road(new Cell(10, 8))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(12, 12)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(14, 8)));
        var geometry = new LandscapeGeometry(builder.build());
        var area = new WorldBounds(-1, -1, 17, 17);
        for (var band : GrassBand.values()) {
            var iterator = GrassField.batch(geometry, area, band).getPathIterator(null);
            var coordinates = new double[6];
            var bounds = new double[4];
            while (!iterator.isDone()) {
                int type = iterator.currentSegment(coordinates);
                if (type == PathIterator.SEG_MOVETO) {
                    bounds = new double[] {coordinates[0], coordinates[1], coordinates[0], coordinates[1]};
                } else if (type == PathIterator.SEG_LINETO) {
                    extend(bounds, coordinates);
                } else {
                    for (int y = (int) Math.floor(bounds[1]); y <= (int) Math.floor(bounds[3]); y++) {
                        for (int x = (int) Math.floor(bounds[0]); x <= (int) Math.floor(bounds[2]); x++) {
                            assertTrue(geometry.surfaceCell(x, y), "Forbidden cell: " + x + "," + y);
                        }
                    }
                }
                iterator.next();
            }
        }
        assertTrue(!geometry.meadowCell(12, 12) && !geometry.meadowCell(13, 13));
        assertTrue(geometry.surfaceCell(5, 8) && !geometry.meadowCell(5, 8));
        assertTrue(!geometry.surfaceCell(7, 8) && !geometry.surfaceCell(8, 8));
    }

    @Test
    void eachProductionContourIsBoundedByOnlyPaddedBlockAndOneCellHalo() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(256).build());
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, (pen, map, area, figures) -> { }, RasterPadding.DEFAULT);
        for (double ratio : List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0)) {
            var area = renderer.plan(7, 9, new RasterScale(ratio, ratio)).area();
            int columns = (int) Math.ceil(area.right()) - (int) Math.floor(area.left()) + 2;
            int rows = (int) Math.ceil(area.bottom()) - (int) Math.floor(area.top()) + 2;
            // Не больше 12 групп по четыре штриха на владельца в одной цветовой полосе.
            int limit = columns * rows * 12 * 4;
            assertTrue(limit <= 24 * 24 * 48);
            for (var band : GrassBand.values()) {
                var iterator = GrassField.batch(geometry, area, band).getPathIterator(null);
                int count = 0;
                var point = new double[6];
                while (!iterator.isDone()) {
                    if (iterator.currentSegment(point) == PathIterator.SEG_MOVETO) {
                        count++;
                    }
                    iterator.next();
                }
                assertTrue(count <= limit);
            }
        }
    }

    private static void extend(double[] bounds, double[] point) {
        bounds[0] = Math.min(bounds[0], point[0]);
        bounds[1] = Math.min(bounds[1], point[1]);
        bounds[2] = Math.max(bounds[2], point[0]);
        bounds[3] = Math.max(bounds[3], point[1]);
    }

    private static int count(PathIterator iterator, int[] bins) {
        int count = 0;
        var point = new double[6];
        var start = new double[2];
        int vertices = 0;
        while (!iterator.isDone()) {
            int type = iterator.currentSegment(point);
            if (type == PathIterator.SEG_MOVETO) {
                start[0] = point[0];
                start[1] = point[1];
                int x = (int) Math.floor(point[0]) - 16;
                int y = (int) Math.floor(point[1]) - 16;
                if (x >= 0 && x < 16 && y >= 0 && y < 10) {
                    bins[y * 16 + x]++;
                    count++;
                }
                vertices = 1;
            } else if (type == PathIterator.SEG_LINETO) {
                assertTrue(Math.hypot(point[0] - start[0], point[1] - start[1]) < 0.09);
                vertices++;
            } else {
                assertEquals(4, vertices);
            }
            iterator.next();
        }
        return count;
    }

    private static void equalPaths(PathIterator first, PathIterator second) {
        var a = new double[6];
        var b = new double[6];
        while (!first.isDone()) {
            assertTrue(!second.isDone());
            int type = first.currentSegment(a);
            assertEquals(type, second.currentSegment(b));
            assertEquals(a[0], b[0]);
            assertEquals(a[1], b[1]);
            first.next();
            second.next();
        }
        assertTrue(second.isDone());
    }
}
