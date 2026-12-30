package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Оба знака физической маски, региональные стыки, отмена и отсутствие морских дублей. */
final class RiverBankDetailsTest {
    private static final int GROUND = 0xff70a649;
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void localRegionsAtRealCrossingMatchWholeReverseAndCropAtNineScales() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var painter = new RiverBankDetails(new RiverLandscapeField(RiverCases.geometry(builder.build())));
        for (double scale : SCALES) {
            compareCrossing(painter, scale);
        }
    }

    private static void compareCrossing(RiverBankDetails painter, double scale) {
        int at = (int) Math.round(16 * 36 * scale);
        int half = (int) Math.round(48 * scale);
        var bounds = new Rectangle(at - half, at - half, half * 2, half * 2);
        var whole = render(painter, bounds, scale, false, true);
        for (boolean reverse : new boolean[]{false, true}) {
            for (int i = 0; i < 4; i++) {
                int index = reverse ? 3 - i : i;
                var part = new Rectangle(bounds.x + index % 2 * half, bounds.y + index / 2 * half, half, half);
                var actual = render(painter, part, scale, false, true);
                assertArrayEquals(pixels(whole.getSubimage(part.x - bounds.x, part.y - bounds.y, half, half)),
                        pixels(actual), "Масштаб " + scale + " часть " + index);
            }
        }
        var crop = new Rectangle(at - half / 2, at - half / 2, half, half);
        assertArrayEquals(pixels(whole.getSubimage(crop.x - bounds.x, crop.y - bounds.y, half, half)),
                pixels(render(painter, crop, scale, false, true)));
    }

    @Test
    void allThreeActualScenesHaveStrictDryAndWetPixelsAtOneAndThree() {
        for (int mode = 0; mode < 3; mode++) {
            var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(mode)));
            var painter = new RiverBankDetails(landscape);
            var field = new RiverBankField(landscape, new ShorePlan(-1, -1, 578, 362));
            for (int scale : new int[]{1, 3}) {
                for (boolean wet : new boolean[]{false, true}) {
                    verifySide(render(painter, new Rectangle(0, 0, 576 * scale, 360 * scale), scale, wet),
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
    void completeFootprintOwnershipComplementsSeaAtMouthAndFarCoast() {
        var builder = new WorldMapBuilder(64);
        RiverCases.river(builder, 10, 10, 11, 10, 12, 10);
        builder.terrain(new Cell(13, 10), Terrain.WATER);
        builder.terrain(new Cell(14, 10), Terrain.WATER);
        var g = RiverCases.geometry(builder.build());
        var field = new RiverLandscapeField(g);
        var ownership = new RiverBankOwnership(g.topology().geography());
        assertTrue(ownership.intersects(new ShorePlan(466, 369, 475, 379)));
        assertTrue(!ownership.intersects(new ShorePlan(468, 369, 475, 379)));
        var painter = new RiverBankDetails(field);
        var remote = new Rectangle(520, 360, 72, 36);
        assertEquals(0, painter.plan(plan(remote, 1)).scratchBytes(new RasterScale(1, 1)));
        for (int pixel : pixels(render(painter, remote, 1, false, true))) {
            assertEquals(GROUND, pixel);
        }
    }

    @Test
    void cancellationPreservesPenAndReopens() {
        var painter = new RiverBankDetails(new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(0))));
        var bounds = new Rectangle(400, 280, 96, 64);
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            configure(pen, bounds, 1);
            var transform = pen.getTransform();
            var color = pen.getColor();
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> painter.draw(pen, painter.plan(plan(bounds, 1))));
            } finally {
                Thread.interrupted();
            }
            assertEquals(transform, pen.getTransform());
            assertEquals(color, pen.getColor());
        } finally {
            pen.dispose();
        }
        assertArrayEquals(pixels(render(painter, bounds, 1, false, true)),
                pixels(render(painter, bounds, 1, false, true)));
    }

    @Test
    void cancellationAfterFirstActualMarkThenRegenerateExact() {
        var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(0)));
        var painter = new RiverBankDetails(landscape);
        var core = new ShorePlan(0, 0, 577, 361);
        var owners = RiverBankPlan.owners(core);
        var field = new RiverBankField(landscape, RiverBankPlan.field(core));
        var band = RiverBankBand.FOAM_NEAR;
        var before = new ArrayList<String>();
        painter.visit(owners, field, band, mark -> before.add(Arrays.toString(mark.coordinates())));
        assertTrue(!before.isEmpty());
        try {
            assertThrows(CancellationException.class, () ->
                    painter.visit(owners, field, band, mark -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
        var after = new ArrayList<String>();
        painter.visit(owners, field, band, mark -> after.add(Arrays.toString(mark.coordinates())));
        assertEquals(before, after);
    }

    private static BufferedImage render(RiverBankDetails painter, Rectangle bounds, double scale, boolean... sides) {
        var image = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            configure(g, bounds, scale);
            painter.draw(g, painter.plan(plan(bounds, scale)), sides);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static ShorePlan plan(Rectangle bounds, double scale) {
        int margin = (int) Math.ceil(12 / scale);
        return new ShorePlan((int) Math.floor(bounds.x / scale) - margin,
                (int) Math.floor(bounds.y / scale) - margin,
                (int) Math.ceil((bounds.x + bounds.width) / scale) + margin + 1,
                (int) Math.ceil((bounds.y + bounds.height) / scale) + margin + 1);
    }

    private static void configure(Graphics2D pen, Rectangle bounds, double scale) {
        pen.setColor(new Color(GROUND));
        pen.fillRect(0, 0, bounds.width, bounds.height);
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        pen.translate(-bounds.x, -bounds.y);
        pen.scale(36 * scale, 36 * scale);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
