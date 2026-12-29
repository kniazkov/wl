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
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import com.kniazkov.war.ui.map.vector.water.ShoreMicroDetails;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Настоящие четыре блока мира, край, остров, пролив и общий порядок compound path. */
class ShoreMicroDetailsRasterTest {
    @Test
    void actualFourBlocksWholeReverseAndWorldEdgeMatchAtNineScales() {
        var geometry = geography();
        var prepared = new PreparedRaster(new VectorScene(geometry, List.of()),
                new Painter(new ShoreMicroDetails(new WaterTopology(geometry))), RasterPadding.DEFAULT);
        for (double ratio : ForestRasterTest.SCALES) {
            var scale = new RasterScale(ratio, ratio);
            // Сравниваем на одном и том же неоднородном фоне; 47 заливок
            // уже проверены независимо на всех масштабах в WaterBlockRasterTest.
            var full = MeadowRasterFixture.onePass(prepared, 0, 0, scale);
            var first = MeadowRasterFixture.assemble(prepared, 0, 0, scale);
            var reverse = MeadowRasterFixture.assemble(prepared, 0, 0, scale, true);
            int split = scale.edgeX(16);
            var difference = MeadowRasterFixture.compare(full, first, split, split);
            assertEquals(0, difference.changed(), () -> scale + ": " + difference);
            assertEquals(0, MeadowRasterFixture.compare(first, reverse, split, split).changed());
        }
    }

    private static LandscapeGeometry geography() {
        var map = new WorldMapBuilder(64);
        for (int y = 0; y <= 33; y++) {
            for (int x = 0; x <= 33; x++) {
                if (y >= 14 + x % 4 || x <= 6 && y <= 4) {
                    map.terrain(new Cell(x, y), Terrain.WATER);
                } else {
                    map.terrain(new Cell(x, y), switch (x / 8) {
                        case 0 -> Terrain.PLAIN;
                        case 1 -> Terrain.HILLS;
                        case 2 -> Terrain.MOUNTAINS;
                        default -> Terrain.FOREST;
                    });
                }
            }
        }
        map.terrain(new Cell(15, 19), Terrain.PLAIN).terrain(new Cell(16, 17), Terrain.FOREST)
                .terrain(new Cell(9, 14), Terrain.RIVER).bridge(new Cell(9, 14));
        return new LandscapeGeometry(map.build());
    }

    private record Painter(ShoreMicroDetails details) implements ScenePainter {
        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
            pen.setColor(new Color(0x208dcb));
            pen.fill(new Rectangle2D.Double(area.left(), area.top(), area.right() - area.left(),
                    area.bottom() - area.top()));
            pen.setColor(new Color(0x317d90));
            pen.fill(new Rectangle2D.Double(8, 0, 15, 32));
            details.draw(pen, details.plan(area));
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            var scale = new RasterScale(
                    Math.clamp(padded.width() / ((area.right() - area.left()) * RasterScale.CELL_PIXELS), .25, 2),
                    Math.clamp(padded.height() / ((area.bottom() - area.top()) * RasterScale.CELL_PIXELS), .25, 2));
            return details.scratchBytes(details.plan(area), scale);
        }
    }
}
