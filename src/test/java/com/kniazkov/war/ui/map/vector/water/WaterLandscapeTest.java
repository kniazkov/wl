package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Объединённый художник сохраняет точные отдельные фазы и строго региональные корни. */
class WaterLandscapeTest {
    @Test
    void combinedPhasesMatchSeparatePaintersAtFractionalScaleAcrossCanonicalStrips() {
        var topology = topology();
        var area = new WorldBounds(1, 4, 11, 13);
        var separate = image(area, 1.2349, pen -> {
            var water = new WaterRenderer(topology);
            water.draw(pen, water.plan(area));
            var waves = new WaterWaves(topology);
            waves.draw(pen, waves.plan(area));
            var strata = new BankStrata(topology);
            strata.draw(pen, strata.plan(area));
            var micro = new ShoreMicroDetails(topology);
            micro.draw(pen, micro.plan(area));
            var stones = new ShoreStones(topology);
            stones.draw(pen, stones.plan(area));
        });
        var combined = image(area, 1.2349, pen -> new WaterLandscape(topology).draw(pen, area));
        assertArrayEquals(pixels(separate), pixels(combined));
    }

    @Test
    void regionalRootsUseExactGlobalSideIncludingAnchorsOutsideTheCurrentArea() {
        var topology = topology();
        var artist = new WaterLandscape(topology);
        var area = new WorldBounds(3, 7, 6, 8);
        var line = new Shoreline(topology);
        var expected = line.sample(new ShorePlan(36, 144, 432, 433));
        var roots = artist.roots(area);
        int wet = 0;
        int dry = 0;
        // Включает дальнюю опору, за пределами обычного halo корней.
        for (int y = 180; y < 400; y += 11) {
            for (int x = 40; x < 400; x += 19) {
                boolean land = expected.distance(x, y) < 0;
                assertEquals(land, roots.dry(x / 36., y / 36.), x + "/" + y);
                if (land) {
                    dry++;
                } else {
                    wet++;
                }
            }
        }
        assertTrue(wet > 0 && dry > 0);
    }

    @Test
    void distantDryAreaMaySkipAllPhasesAndDeepWaterStillRenders() {
        var topology = topology();
        var layer = new WaterLandscape(topology);
        var dry = new WorldBounds(48, 48, 52, 52);
        var dark = new WorldBounds(1, 30, 5, 35);
        assertTrue(!layer.nearWater(dry));
        assertTrue(layer.nearWater(dark));
        var roots = layer.roots(dry);
        assertTrue(roots.dry(50, 50));
        var first = image(dark, 1, pen -> layer.draw(pen, dark));
        var separate = image(dark, 1, pen -> {
            var water = new WaterRenderer(topology);
            water.draw(pen, water.plan(dark));
            var waves = new WaterWaves(topology);
            waves.draw(pen, waves.plan(dark));
            var strata = new BankStrata(topology);
            strata.draw(pen, strata.plan(dark));
            var micro = new ShoreMicroDetails(topology);
            micro.draw(pen, micro.plan(dark));
            var stones = new ShoreStones(topology);
            stones.draw(pen, stones.plan(dark));
        });
        assertArrayEquals(pixels(separate), pixels(first));
    }

    private static WaterTopology topology() {
        var map = new WorldMapBuilder(64);
        for (int y = 8; y < 40; y++) {
            for (int x = 0; x < 20; x++) {
                if (y != 8 || x % 3 != 0) {
                    map.terrain(new Cell(x, y), Terrain.WATER);
                }
            }
        }
        map.terrain(new Cell(4, 7), Terrain.FOREST);
        map.terrain(new Cell(6, 7), Terrain.HILLS);
        map.terrain(new Cell(8, 7), Terrain.MOUNTAINS);
        map.terrain(new Cell(2, 8), Terrain.RIVER);
        return new WaterTopology(new LandscapeGeometry(map.build()));
    }

    private static BufferedImage image(WorldBounds area, double scale, java.util.function.Consumer<Graphics2D> draw) {
        var result = new BufferedImage((int) Math.ceil((area.right() - area.left()) * 36 * scale),
                (int) Math.ceil((area.bottom() - area.top()) * 36 * scale), BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = result.createGraphics();
        try {
            pen.setColor(new Color(0x70a649));
            pen.fillRect(0, 0, result.getWidth(), result.getHeight());
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.translate(-area.left() * 36 * scale, -area.top() * 36 * scale);
            pen.scale(36 * scale, 36 * scale);
            draw.accept(pen);
        } finally {
            pen.dispose();
        }
        return result;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
