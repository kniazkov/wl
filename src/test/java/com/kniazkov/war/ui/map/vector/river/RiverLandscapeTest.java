package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShoreField;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.WaterLandscape;
import com.kniazkov.war.ui.map.vector.water.WaterTopology;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.function.DoubleBinaryOperator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет единственный проход и переключение между совместным и прежним морским художником. */
final class RiverLandscapeTest {
    @Test
    void mixedFacadeMatchesExplicitSevenPhasesAndKeepsBothSeaDetailPasses() {
        var geography = new LandscapeGeometry(RiverCases.reference(2));
        var facade = new RiverLandscape(geography);
        var expected = new Explicit(geography);
        var bounds = new Rectangle(20, 204, 440, 156);
        var actual = RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, 1, facade::draw));
        var all = RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, 1,
                (pen, area) -> expected.draw(pen, area, true, true)));
        assertArrayEquals(all, actual);
        assertFalse(Arrays.equals(actual, RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, 1,
                (pen, area) -> expected.draw(pen, area, false, true)))), "Потерян морской берег");
        assertFalse(Arrays.equals(actual, RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, 1,
                (pen, area) -> expected.draw(pen, area, true, false)))), "Потеряны морские камни");
    }

    @Test
    void nineScalesKeepMixedRegionsExactInBothOrdersAndCrop() {
        var b = RiverCases.mixed();
        RiverCases.river(b, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        b.terrain(new Cell(15, 17), Terrain.WATER);
        var facade = new RiverLandscape(new LandscapeGeometry(b.build()));
        for (double scale : RiverLandscapeRaster.SCALES) {
            compareCrossing(facade, scale);
        }
    }

    private static void compareCrossing(RiverLandscape facade, double scale) {
        int at = (int) Math.round(16 * 36 * scale);
        int half = (int) Math.round(48 * scale);
        var bounds = new Rectangle(at - half, at - half, half * 2, half * 2);
        var whole = RiverLandscapeRaster.render(bounds, scale, facade::draw);
        for (boolean reverse : new boolean[]{false, true}) {
            for (int i = 0; i < 4; i++) {
                int index = reverse ? 3 - i : i;
                var part = new Rectangle(bounds.x + index % 2 * half, bounds.y + index / 2 * half, half, half);
                assertRegion(facade, scale, bounds, whole, part);
            }
        }
        assertRegion(facade, scale, bounds, whole, new Rectangle(at - half / 2, at - half / 2, half, half));
    }

    private static void assertRegion(RiverLandscape facade, double scale, Rectangle bounds,
                                     java.awt.image.BufferedImage whole, Rectangle part) {
        var actual = RiverLandscapeRaster.render(part, scale, facade::draw);
        assertArrayEquals(RiverLandscapeRaster.crop(whole, part, bounds), RiverLandscapeRaster.pixels(actual),
                "Масштаб " + scale + " часть " + part);
    }

    @Test
    void riverFreeAndFarSeaInMixedWorldRemainOldPixels() {
        for (boolean river : new boolean[]{false, true}) {
            var geo = sea(river);
            var facade = new RiverLandscape(geo);
            var old = new WaterLandscape(new WaterTopology(geo));
            var far = new Rectangle(7 * 36, 2 * 36, 4 * 36, 4 * 36);
            for (double scale : RiverLandscapeRaster.SCALES) {
                var area = scaled(far, scale);
                assertArrayEquals(RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(area, scale, old::draw)),
                        RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(area, scale, facade::draw)));
            }
            if (river) {
                // Большой запрос вынужден вызвать общий художник, малый
                // — прежнее море. Пиксели вдали не могут зависеть от выбора.
                var full = new Rectangle(0, 2 * 36, 11 * 36, 4 * 36);
                assertRegion(facade, 1, full, RiverLandscapeRaster.render(full, 1, facade::draw), far);
            }
        }
    }

    private static Rectangle scaled(Rectangle rectangle, double scale) {
        return new Rectangle((int) Math.round(rectangle.x * scale), (int) Math.round(rectangle.y * scale),
                (int) Math.round(rectangle.width * scale), (int) Math.round(rectangle.height * scale));
    }

    private static LandscapeGeometry sea(boolean river) {
        var b = new WorldMapBuilder(64);
        for (int y = 4; y < 9; y++) {
            for (int x = 1; x < 14; x++) {
                b.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        if (river) {
            RiverCases.river(b, 1, 1, 1, 2, 1, 3);
        }
        return new LandscapeGeometry(b.build());
    }

    @Test
    void rootsUseGlobalProtectedSignEvenForOutOfAreaQueries() {
        for (int mode = 0; mode < 3; mode++) {
            var geo = new LandscapeGeometry(RiverCases.reference(mode));
            var facade = new RiverLandscape(geo);
            var numeric = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geo)));
            var expected = numeric.region(new ShorePlan(0, 0, 577, 361));
            var roots = facade.roots(new WorldBounds(0, 0, 16, 10));
            var crop = facade.roots(new WorldBounds(8, 4, 9, 5));
            int wet = 0;
            int dry = 0;
            for (int y = 0; y < 360; y += 17) {
                for (int x = 0; x < 576; x += 19) {
                    boolean land = expected.sample(x, y).distance() < 0;
                    assertEquals(land, roots.dry(x / 36.0, y / 36.0));
                    assertEquals(land, crop.dry(x / 36.0, y / 36.0));
                    dry += land ? 1 : 0;
                    wet += land ? 0 : 1;
                }
            }
            assertTrue(wet > 0 && dry > 0);
        }
    }

    @Test
    void dryWorldIsNoOpAndInterruptedFacadeCannotPublish() {
        var geo = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var facade = new RiverLandscape(geo);
        assertFalse(facade.nearWater(new WorldBounds(0, 0, 2, 2)));
        var bounds = new Rectangle(0, 0, 100, 100);
        var pixels = RiverLandscapeRaster.pixels(RiverLandscapeRaster.render(bounds, 1, facade::draw));
        assertTrue(Arrays.stream(pixels).allMatch(p -> p == RiverLandscapeRaster.GROUND));
        var mixed = new RiverLandscape(sea(true));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> RiverLandscapeRaster.render(bounds, 1, mixed::draw));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    private static final class Explicit {
        private final RiverLandscapeField field;
        private final WaterLandscape sea;

        Explicit(LandscapeGeometry geo) {
            sea = new WaterLandscape(new WaterTopology(geo));
            field = new RiverLandscapeField(new RiverGeometry(new RiverTopology(geo)));
        }

        void draw(Graphics2D pen, WorldBounds area, boolean banks, boolean stones) {
            var renderer = new RiverRenderer(field);
            renderer.draw(pen, renderer.plan(area));
            var waves = new RiverWaves(field);
            waves.draw(pen, waves.plan(area));
            var streaks = new RiverStreaks(field);
            streaks.draw(pen, streaks.plan(area));
            if (banks) {
                sea.drawMixedBanks(pen, area, this::distance);
            }
            var riverBanks = new RiverBankDetails(field);
            riverBanks.draw(pen, riverBanks.plan(area));
            if (stones) {
                sea.drawMixedStones(pen, area, this::distance);
            }
            var riverStones = new RiverStones(field);
            riverStones.draw(pen, riverStones.plan(area));
        }

        private DoubleBinaryOperator distance(ShoreField shore) {
            var region = field.region(shore.plan());
            return (x, y) -> region.sample((int) Math.round(x), (int) Math.round(y)).distance();
        }
    }
}
