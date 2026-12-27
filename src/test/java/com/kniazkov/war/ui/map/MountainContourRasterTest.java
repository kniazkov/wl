package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.hill.HillContours;
import com.kniazkov.war.ui.map.vector.hill.HillField;
import com.kniazkov.war.ui.map.vector.hill.HillProjector;
import com.kniazkov.war.ui.map.vector.meadow.MeadowGround;
import com.kniazkov.war.ui.map.vector.mountain.MountainRenderer;
import com.kniazkov.war.ui.map.vector.mountain.MountainTerrain;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainContourRasterTest {
    private static final List<Double> SCALES = List.of(.25, .5, .75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void fourRealBlocksMatchIndependentOnePassAtElevenScalesIncludingAnisotropicAndEdge() {
        var prepared = prepared();
        var scales = new ArrayList<RasterScale>();
        for (double scale : SCALES) {
            scales.add(new RasterScale(scale, scale));
        }
        scales.add(new RasterScale(.25, 2));
        scales.add(new RasterScale(2, .25));
        for (var scale : scales) {
            var assembled = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var difference = MeadowRasterFixture.compare(assembled, full, scale.edgeX(16), scale.edgeY(16));
            assertEquals(0, difference.seam(), () -> scale + ": " + difference);
            assertEquals(0, difference.changed(), () -> scale + ": " + difference);
        }
    }

    @Test
    void reverseAndCancellationAndNonemptyRealImage() {
        var prepared = prepared();
        var scale = new RasterScale(1.2349, 1.2349);
        var forward = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
        var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
        assertEquals(0, MeadowRasterFixture.compare(forward, reverse, scale.edgeX(16), scale.edgeY(16)).changed());
        assertTrue(java.util.Arrays.stream(MeadowRasterFixture.pixels(forward)).anyMatch(p -> p != 0xff70a649));
        var renderer = new BlockRasterizer(prepared.scene(), prepared.painter(), prepared.padding());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> renderer.rasterize(0, 0, scale));
        } finally {
            Thread.interrupted();
        }
    }

    private static PreparedRaster prepared() {
        var map = new WorldMapBuilder(64);
        for (int y = 0; y < 22; y++) {
            for (int x = 0; x < 22; x++) {
                if (x + y < 4 || x > 12 && x < 19 && y > 12 && y != 16) {
                    map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                }
            }
        }
        map.terrain(new Cell(3, 8), Terrain.MOUNTAINS);
        for (int x = 11; x <= 20; x++) {
            map.road(new Cell(x, 16));
        }
        var world = map.build();
        var geometry = new LandscapeGeometry(world);
        var renderer = new MountainRenderer(new MountainTerrain(geometry, RoadSegment.on(world)));
        return new PreparedRaster(new VectorScene(geometry, List.of()), new Painter(renderer), RasterPadding.DEFAULT);
    }

    @Test
    void all81MaximumPaddingRealWorldPhaseBudgets() {
        var map = new WorldMapBuilder(256);
        var hills = new WorldMapBuilder(256);
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
                hills.terrain(new Cell(x, y), Terrain.HILLS);
            }
        }
        var geometry = new LandscapeGeometry(map.build());
        var mountain = new MountainRenderer(new MountainTerrain(geometry, List.of()));
        var hill = new HillProjector(new HillField(new LandscapeGeometry(hills.build())));
        var scene = new VectorScene(geometry, List.of());
        var renderer = new BlockRasterizer(scene, new Painter(mountain),
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double x : SCALES) {
            for (double y : SCALES) {
                var rp = renderer.plan(7, 9, new RasterScale(x, y));
                var hp = hill.plan(rp.area());
                long mountainBytes = rp.scratchBytes();
                long hillBytes = hp.pixelBytes() + HillContours.scratchBytes(hp);
                long total = rp.pixelBytes() - mountainBytes + MeadowGround.scratchBytes(rp.padded())
                        + Math.max(mountainBytes, hillBytes);
                assertTrue(total <= RasterCache.DEFAULT_BUDGET, "Резерв: " + total);
            }
        }
    }

    private record Painter(MountainRenderer renderer) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(0x70a649));
            pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            renderer.draw(pen, renderer.plan(area));
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return renderer.scratchBytes(renderer.plan(area));
        }
    }
}
