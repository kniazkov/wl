package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.PreparedRaster;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.WaterRenderer;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Реальные карты и все 47 слоёв в четырёх полных блоках, включая край мира. */
class WaterBlockRasterTest {
    @Test
    void exactWholeFourBlocksAndReverseAtAllNineScales() {
        var prepared = prepare();
        for (double ratio : ForestRasterTest.SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var reference = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(reference, first, split, split);
            assertEquals(0, difference.changed(), () -> scale + ": " + difference);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, split, split).changed());
        }
    }

    private static PreparedRaster prepare() {
        var map = new WorldMapBuilder(64);
        for (int y = 0; y <= 33; y++) {
            for (int x = 0; x <= 33; x++) {
                if (y >= 14 + x % 5 || x <= 3 && y <= 4) {
                    map.terrain(new Cell(x, y), Terrain.WATER);
                } else {
                    map.terrain(new Cell(x, y), switch (x / 7 % 4) {
                        case 1 -> Terrain.HILLS;
                        case 2 -> Terrain.MOUNTAINS;
                        case 3 -> Terrain.FOREST;
                        default -> Terrain.PLAIN;
                    });
                }
            }
        }
        map.terrain(new Cell(15, 19), Terrain.PLAIN);
        map.terrain(new Cell(8, 14), Terrain.RIVER).bridge(new Cell(8, 14));
        var geometry = new LandscapeGeometry(map.build());
        var renderer = new WaterRenderer(new WaterTopology(geometry));
        return new PreparedRaster(new VectorScene(geometry, List.of()), new Painter(renderer), RasterPadding.DEFAULT);
    }

    private record Painter(WaterRenderer water) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(0x70a649));
            pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            pen.setColor(new Color(0x769958));
            pen.fill(new Rectangle2D.Double(8, 0, 15, 32));
            water.draw(pen, water.plan(area));
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            return water.scratchBytes(water.plan(area));
        }
    }
}
