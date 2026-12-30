package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.river.RiverGeometry;
import com.kniazkov.war.ui.map.vector.river.RiverLandscapeField;
import com.kniazkov.war.ui.map.vector.river.RiverTopology;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Морское дополнение C/D не повторяет ни материалы, ни A и проверяет оба знака. */
final class WaterMixedDetailsTest {
    private static final WorldBounds AREA = new WorldBounds(0, 0, 6, 5);
    private static final int GROUND = 0xff70a649;

    @Test
    void identityMaskExactlyKeepsAllAcceptedSeaDetailsAndOppositeMaskPaintsNothing() {
        var topology = new WaterTopology(geography());
        var sea = new WaterLandscape(topology);
        for (int scale : new int[]{1, 3}) {
            int[] expected = pixels(scale, pen -> {
                var strata = new BankStrata(topology);
                var micro = new ShoreMicroDetails(topology);
                var stones = new ShoreStones(topology);
                strata.draw(pen, strata.plan(AREA));
                micro.draw(pen, micro.plan(AREA));
                stones.draw(pen, stones.plan(AREA));
            });
            int[] actual = pixels(scale, pen -> draw(sea, pen, shore -> shore::distance));
            assertArrayEquals(expected, actual);
            assertTrue(Arrays.stream(actual).anyMatch(p -> p != GROUND));
            int[] rejected = pixels(scale, pen -> draw(sea, pen, field -> (x, y) -> -field.distance(x, y)));
            assertTrue(Arrays.stream(rejected).allMatch(p -> p == GROUND));
        }
    }

    @Test
    void actualMouthSeaDetailsStayOutsideRiverAndOnIntersectionOfSigns() {
        var geography = geography();
        var topology = new WaterTopology(geography);
        var sea = new WaterLandscape(topology);
        var field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geography)));
        var plan = ShorePlan.forArea(AREA);
        var combined = field.region(plan);
        var old = new Shoreline(topology).sample(plan);
        for (int scale : new int[]{1, 3}) {
            int[] actual = pixels(scale, pen -> draw(sea, pen, shore -> {
                var region = field.region(shore.plan());
                return (x, y) -> region.sample((int) Math.round(x), (int) Math.round(y)).distance();
            }));
            int count = 0;
            int width = 216 * scale;
            for (int i = 0; i < actual.length; i++) {
                if (actual[i] != GROUND) {
                    double x = (i % width + .5) / scale;
                    double y = (i / width + .5) / scale;
                    var cell = new Cell((int) (x / 36), (int) (y / 36));
                    assertTrue(geography.terrain(cell) != Terrain.RIVER);
                    float sign = combined.sample((int) Math.round(x), (int) Math.round(y)).distance();
                    assertTrue(sign * old.distance(x, y) > 0);
                    count++;
                }
            }
            assertTrue(count > 0, "Потеряны все морские детали");
        }
    }

    private static void draw(WaterLandscape sea, Graphics2D pen, Function<ShoreField, DoubleBinaryOperator> sign) {
        sea.drawMixedBanks(pen, AREA, sign);
        sea.drawMixedStones(pen, AREA, sign);
    }

    private static int[] pixels(int scale, Consumer<Graphics2D> draw) {
        var image = new BufferedImage(216 * scale, 180 * scale, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(GROUND));
            pen.fillRect(0, 0, image.getWidth(), image.getHeight());
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            pen.scale(36.0 * scale, 36.0 * scale);
            draw.accept(pen);
        } finally {
            pen.dispose();
        }
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static LandscapeGeometry geography() {
        var b = new WorldMapBuilder(64);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 6; x++) {
                var cell = new Cell(x, y);
                if (y >= 3) {
                    b.terrain(cell, Terrain.WATER);
                } else if (x == 2 && y > 0) {
                    b.terrain(cell, Terrain.RIVER);
                } else {
                    b.terrain(cell, Terrain.HILLS);
                }
            }
        }
        return new LandscapeGeometry(b.build());
    }
}
