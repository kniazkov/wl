package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Детерминированный x-first поток по исправленному берегу и полная маска фигур. */
class BankStrataTest {
    private static final int BACKGROUND = 0xff70a649;

    @Test
    void originalTrialThresholdGradientAndDepthRetainExactRandomConsumption() {
        var noise = new ShoreNoise(85215);
        var rand = new WaveRandom(1);
        var baseline = new WaveRandom(1);
        var invalid = new BankStratumGenerator((x, y) -> .2f, (x, y) -> .31f, (x, y) -> -3f, noise);
        assertNull(invalid.trial(0, 0, rand));
        assertEquals(baseline.next(), rand.next());
        var gradient = new BankStratumGenerator((x, y) -> .2f, (x, y) -> .5f,
                (x, y) -> -y, noise);
        rand = new WaveRandom(1);
        baseline = new WaveRandom(1);
        assertNull(gradient.trial(0, 0, rand));
        assertEquals(baseline.next(), rand.next());
        var valid = new BankStratumGenerator((x, y) -> .2f, (x, y) -> .5f, (x, y) -> -3f, noise);
        rand = new WaveRandom(1);
        baseline = new WaveRandom(1);
        baseline.next();
        var stratum = valid.trial(0, 0, rand);
        assertEquals(.6 + baseline.next() * 1.6, stratum.radius());
        assertEquals(9, stratum.depth());
        assertEquals(baseline.next(), rand.next());
        assertTrue(stratum.footprint().left() >= -12 && stratum.footprint().bottom() <= 13);
        var blocked = new BankStratumGenerator((x, y) -> y == 0 ? .2f : 0, (x, y) -> .5f,
                (x, y) -> -3f, noise);
        rand = new WaveRandom(1);
        baseline = new WaveRandom(1);
        baseline.next();
        baseline.next();
        assertNull(blocked.trial(0, 0, rand));
        assertEquals(baseline.next(), rand.next());
    }

    @Test
    void allExtremePolygonBoundsFitOwnerHaloAndLookahead() {
        for (double radius : new double[]{.6, 2.2}) {
            for (double lean : new double[]{-1.65, 1.65}) {
                for (int depth = 1; depth <= 9; depth++) {
                    var stratum = new BankStratum(100, 100, radius, depth, lean);
                    var bounds = stratum.footprint();
                    assertTrue(bounds.left() >= 88 && bounds.right() <= 113);
                    assertTrue(bounds.top() >= 88 && bounds.bottom() <= 113);
                }
            }
        }
    }

    @Test
    void fourLandKindsIslandChannelMouthAndNoWaterNeverPaintWrongSide() {
        // Четыре вида берега, отдельный остров и полуостров с узким проливом.
        var source = new ShoreSource(16, 10, (x, y) -> {
            if (x == 7 && y == 5) {
                return Terrain.RIVER;
            }
            if (y >= 7 && !(x == 2 && y == 8) || x == 8 && y == 6) {
                return Terrain.WATER;
            }
            return switch (x / 4) {
                case 0 -> Terrain.PLAIN;
                case 1 -> Terrain.HILLS;
                case 2 -> Terrain.MOUNTAINS;
                default -> Terrain.FOREST;
            };
        });
        var line = new Shoreline(source, 84615);
        var strata = new BankStrata(line, 84615, true);
        var region = new ShorePlan(0, 0, 577, 361);
        var field = new ShoreDetailField(region, line);
        var first = new ArrayList<BankStratum>();
        strata.visit(field, first::add);
        assertFalse(first.isEmpty());
        var again = new ArrayList<BankStratum>();
        strata.visit(field, again::add);
        assertEquals(first, again);
        verifyOrder(first, field);
        verifyPixels(line, strata, region, true);
        var dry = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.HILLS), 84615);
        verifyPixels(dry, new BankStrata(dry, 84615, false), region, false);
        var sea = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.WATER), 84615);
        verifyPixels(sea, new BankStrata(sea, 84615, true), region, false);
    }

    @Test
    void interruptedTrialStreamStopsWithoutCompletingStrip() {
        var line = new Shoreline(ShoreOracleFixtures.cases().getFirst().source(), 84615);
        var artist = new BankStrata(line, 84615, true);
        var field = new ShoreDetailField(new ShorePlan(0, 0, 577, 361), line);
        try {
            assertThrows(CancellationException.class, () -> artist.visit(field, stratum ->
                    Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
    }

    private static void verifyOrder(List<BankStratum> strata, ShoreDetailField field) {
        BankStratum previous = null;
        for (var stratum : strata) {
            assertTrue(field.validOwner(stratum.x(), stratum.y()));
            assertTrue(field.riverFree(stratum.footprint()));
            assertTrue(field.shore().base().hill(stratum.x(), stratum.y()) >= .32);
            float bank = field.bank(stratum.x(), stratum.y());
            assertTrue(bank >= .12 && bank <= .27);
            assertTrue(stratum.depth() >= 1 && stratum.depth() <= 9);
            if (previous != null) {
                assertTrue(stratum.x() > previous.x() || stratum.x() == previous.x() && stratum.y() > previous.y());
            }
            previous = stratum;
        }
    }

    private static void verifyPixels(Shoreline line, BankStrata strata, ShorePlan region, boolean visible) {
        var image = new BufferedImage(576 * 3, 360 * 3, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(BACKGROUND));
            pen.fillRect(0, 0, image.getWidth(), image.getHeight());
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.scale(108., 108.);
            strata.draw(pen, strata.plan(new WorldBounds(0, 0, 16, 10)));
        } finally {
            pen.dispose();
        }
        var fields = new ShoreDetailField(region, line);
        int changed = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != BACKGROUND) {
                    double u = (x + .5) / 3;
                    double v = (y + .5) / 3;
                    assertEquals(ShoreField.Side.LAND, fields.shore().side(u, v));
                    assertFalse(fields.river(u, v));
                    changed++;
                }
            }
        }
        assertEquals(visible, changed > 0);
    }
}
