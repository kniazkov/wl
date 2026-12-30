package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные знаковые маски камней и итоговый порядок четырёх фаз. */
final class RiverStonesTest {
    private static final int GROUND = 0xff70a649;
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void rowSortIsStableForEqualYAndReusedForNextRow() {
        var row = new RiverStoneRow(3);
        var a = new RiverStoneCandidate(3, 1, 3.3, 1.3, 1, 1);
        var b = new RiverStoneCandidate(4, 1, 4.3, .6, 1, 1);
        var c = new RiverStoneCandidate(5, 1, 5.3, 1.3, 1, 1);
        row.add(a);
        row.add(b);
        row.add(c);
        var received = new ArrayList<RiverStoneCandidate>();
        row.drain(1, received::add);
        assertEquals(List.of(b, a, c), received);
        row.add(new RiverStoneCandidate(3, 2, 3.0, 1.5, 1, 1));
        received.clear();
        row.drain(2, received::add);
        assertEquals(1, received.size());
        assertTrue(received.getFirst().y() > a.y());
    }

    @Test
    void bothSignsOfAllThreeActualScenesRemainStrictAtOneAndThree() {
        for (int mode = 0; mode < 3; mode++) {
            var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(mode)));
            var painter = new RiverStones(landscape);
            var field = new RiverBankField(landscape, new ShorePlan(-1, -1, 578, 362));
            int wake = 0;
            var core = new ShorePlan(0, 0, 577, 361);
            var samples = new RiverBankField(landscape, RiverStonePlan.field(core));
            var owners = RiverStonePlan.owners(core);
            var marks = new ArrayList<RiverStoneShape>();
            painter.visit(owners, samples, true, marks::add);
            for (var mark : marks) {
                if (mark.wake() != null) {
                    wake++;
                    assertTrue(mark.candidate().radius() > .8 && mark.candidate().distance() > 0);
                }
            }
            assertTrue(wake > 0, "Нет ориентированных струй в сцене " + mode);
            for (int scale : new int[]{1, 3}) {
                for (boolean wet : new boolean[]{false, true}) {
                    verifySide(renderStones(painter, new Rectangle(0, 0, 576 * scale, 360 * scale), scale, wet),
                            field, scale, wet);
                }
            }
        }
    }

    private static void verifySide(BufferedImage image, RiverBankField field, int scale, boolean wet) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != GROUND) {
                    double d = field.sign((x + .5) / scale, (y + .5) / scale);
                    assertTrue(wet ? d > 0 : d < 0, "Недопустимая сторона " + x + "," + y);
                    count++;
                }
            }
        }
        assertTrue(count > 0, "Пустая сторона " + wet);
    }

    @Test
    void completeDecorRegionsMatchWholeReverseAndCropAtNineScales() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var painter = new RiverDecor(new RiverLandscapeField(RiverCases.geometry(builder.build())));
        for (double scale : SCALES) {
            compareCrossing(painter, scale);
        }
    }

    private static void compareCrossing(RiverDecor painter, double scale) {
        int at = (int) Math.round(16 * 36 * scale);
        int half = (int) Math.round(48 * scale);
        var bounds = new Rectangle(at - half, at - half, half * 2, half * 2);
        var whole = renderDecor(painter, bounds, scale);
        for (boolean reverse : new boolean[]{false, true}) {
            for (int i = 0; i < 4; i++) {
                int index = reverse ? 3 - i : i;
                var part = new Rectangle(bounds.x + index % 2 * half, bounds.y + index / 2 * half, half, half);
                var actual = renderDecor(painter, part, scale);
                assertArrayEquals(pixels(whole.getSubimage(part.x - bounds.x, part.y - bounds.y, half, half)),
                        pixels(actual), "Масштаб " + scale + " часть " + index);
            }
        }
        var crop = new Rectangle(at - half / 2, at - half / 2, half, half);
        assertArrayEquals(pixels(whole.getSubimage(crop.x - bounds.x, crop.y - bounds.y, half, half)),
                pixels(renderDecor(painter, crop, scale)));
    }

    @Test
    void standaloneCompositionMatchesExplicitAThenBThenCThenD() {
        var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(0)));
        var painter = new RiverDecor(landscape);
        var bounds = new Rectangle(350, 200, 180, 150);
        var actual = renderDecor(painter, bounds, 1);
        var expected = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = expected.createGraphics();
        try {
            configure(pen, bounds, 1);
            var area = area(bounds, 1);
            var waves = new RiverWaves(landscape);
            var streaks = new RiverStreaks(landscape);
            var bank = new RiverBankDetails(landscape);
            var stones = new RiverStones(landscape);
            waves.draw(pen, waves.plan(area));
            streaks.draw(pen, streaks.plan(area));
            bank.draw(pen, bank.plan(area));
            stones.draw(pen, stones.plan(area));
        } finally {
            pen.dispose();
        }
        assertArrayEquals(pixels(expected), pixels(actual));
    }

    @Test
    void farSeaHasNoRiverStonesAndCancellationDoesNotChangePen() {
        var builder = new WorldMapBuilder(64);
        for (int x = 3; x < 7; x++) {
            builder.terrain(new Cell(x, 4), Terrain.WATER);
        }
        var painter = new RiverStones(new RiverLandscapeField(RiverCases.geometry(builder.build())));
        var bounds = new Rectangle(3 * 36, 3 * 36, 120, 100);
        var plan = painter.plan(area(bounds, 1));
        assertEquals(0, plan.scratchBytes(new RasterScale(1, 1)));
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            configure(pen, bounds, 1);
            var transform = pen.getTransform();
            var color = pen.getColor();
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> painter.draw(pen, plan));
            } finally {
                Thread.interrupted();
            }
            assertEquals(transform, pen.getTransform());
            assertEquals(color, pen.getColor());
        } finally {
            pen.dispose();
        }
        for (int pixel : pixels(renderStones(painter, bounds, 1, true))) {
            assertEquals(GROUND, pixel);
        }
    }

    @Test
    void cancellationAfterActualStoneThenStableRegeneration() {
        var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(0)));
        var painter = new RiverStones(landscape);
        var core = new ShorePlan(0, 0, 577, 361);
        var owners = RiverStonePlan.owners(core);
        var field = new RiverBankField(landscape, RiverStonePlan.field(core));
        var before = new ArrayList<RiverStoneShape>();
        painter.visit(owners, field, true, before::add);
        assertTrue(!before.isEmpty());
        try {
            assertThrows(CancellationException.class, () ->
                    painter.visit(owners, field, true, shape -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
        var after = new ArrayList<RiverStoneShape>();
        painter.visit(owners, field, true, after::add);
        assertEquals(RiverStoneOracleTest.rows(before), RiverStoneOracleTest.rows(after));
    }

    private static BufferedImage renderStones(RiverStones painter, Rectangle bounds, double scale, boolean wet) {
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            configure(pen, bounds, scale);
            painter.draw(pen, painter.plan(area(bounds, scale)), wet);
        } finally {
            pen.dispose();
        }
        return image;
    }

    private static BufferedImage renderDecor(RiverDecor painter, Rectangle bounds, double scale) {
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            configure(pen, bounds, scale);
            painter.draw(pen, painter.plan(area(bounds, scale)));
        } finally {
            pen.dispose();
        }
        return image;
    }

    private static WorldBounds area(Rectangle bounds, double scale) {
        double margin = Math.ceil(12 / scale);
        double cell = RasterScale.CELL_PIXELS;
        return new WorldBounds((bounds.x / scale - margin) / cell, (bounds.y / scale - margin) / cell,
                ((bounds.x + bounds.width) / scale + margin) / cell,
                ((bounds.y + bounds.height) / scale + margin) / cell);
    }

    private static void configure(Graphics2D pen, Rectangle bounds, double scale) {
        pen.setColor(new Color(GROUND));
        pen.fillRect(0, 0, bounds.width, bounds.height);
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        pen.translate(-bounds.x, -bounds.y);
        pen.scale(RasterScale.CELL_PIXELS * scale, RasterScale.CELL_PIXELS * scale);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
