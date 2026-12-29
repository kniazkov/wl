package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.util.ArrayList;
import java.util.List;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Реальные поля и итоговые пиксели художника, а не схематический штрих. */
final class RiverStreaksTest {
    private static final int GROUND = 0x70a649;
    private static final double[] SCALES = {.25, .5, .75, 1, 1.2349, 1.25, 1.5, 1.75, 2};

    @Test
    void localRegionsAtRealBlockCrossingMatchWholeReverseAndCropAtNineScales() {
        var builder = RiverCases.mixed();
        RiverCases.river(builder, 15, 16, 16, 16, 16, 17, 16, 18, 17, 18);
        builder.terrain(new Cell(15, 17), Terrain.WATER);
        var painter = new RiverStreaks(new RiverLandscapeField(RiverCases.geometry(builder.build())));
        for (double scale : SCALES) {
            compareCrossing(painter, scale);
        }
    }

    private static void compareCrossing(RiverStreaks painter, double scale) {
        // Физические границы рассчитываются один раз в глобальной сетке;
        // четыре самостоятельных региона пересекают настоящий стык 16/16.
        int at = (int) Math.round(16 * 36 * scale);
        int half = (int) Math.round(48 * scale);
        var bounds = new Rectangle(at - half, at - half, half * 2, half * 2);
        var whole = render(painter, bounds, scale);
        for (boolean reverse : new boolean[]{false, true}) {
            for (int i = 0; i < 4; i++) {
                int index = reverse ? 3 - i : i;
                var part = new Rectangle(bounds.x + index % 2 * half, bounds.y + index / 2 * half, half, half);
                var actual = render(painter, part, scale);
                assertArrayEquals(pixels(whole.getSubimage(part.x - bounds.x, part.y - bounds.y, half, half)),
                        pixels(actual), "Масштаб " + scale + " часть " + index);
            }
        }
        var crop = new Rectangle(at - half / 2, at - half / 2, half, half);
        assertArrayEquals(pixels(whole.getSubimage(crop.x - bounds.x, crop.y - bounds.y, half, half)),
                pixels(render(painter, crop, scale)));
    }

    @Test
    void allThreeScenesHaveLongitudinalMarksAndNoDryPixels() {
        for (int mode = 0; mode < 3; mode++) {
            var geometry = RiverCases.geometry(RiverCases.reference(mode));
            var landscape = new RiverLandscapeField(geometry);
            var painter = new RiverStreaks(landscape);
            var bounds = new Rectangle(0, 0, 576, 360);
            var visible = plan(bounds, 1);
            var plan = painter.plan(visible);
            var field = landscape.region(plan.field());
            var marks = marks(painter, landscape, visible, visible);
            assertTrue(!marks.isEmpty(), "Нет продольных следов " + mode);
            verifyWet(render(painter, bounds, 1), field, 1);
            verifyWet(render(painter, new Rectangle(0, 0, 1728, 1080), 3), field, 3);
        }
    }

    private static void verifyWet(BufferedImage image, RiverField field, int scale) {
        // Проверяется именно каждая физическая изменённая точка, в том числе AA.
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != (0xff000000 | GROUND)) {
                    int u = (int) Math.round((x + .5) / scale);
                    int v = (int) Math.round((y + .5) / scale);
                    assertTrue(field.sample(u, v).wet(), "Сухой пиксель " + u + "," + v);
                }
            }
        }
    }

    @Test
    void noRiverDrawsNothingAndCancellationDoesNotChangePen() {
        var map = new WorldMapBuilder(64);
        for (int y = 3; y < 7; y++) {
            for (int x = 3; x < 7; x++) {
                map.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var geometry = RiverCases.geometry(map.build());
        var painter = new RiverStreaks(new RiverLandscapeField(geometry));
        var bounds = new Rectangle(3 * 36 - 15, 3 * 36 - 15, 180, 180);
        var old = image(bounds);
        var g = old.createGraphics();
        var plan = painter.plan(plan(bounds, 1));
        assertEquals(0, painter.scratchBytes(plan));
        try {
            configure(g, bounds, 1);
            var transform = g.getTransform();
            g.setColor(Color.ORANGE);
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> painter.draw(g, plan));
            } finally {
                Thread.interrupted();
            }
            assertEquals(transform, g.getTransform());
            assertEquals(Color.ORANGE, g.getColor());
        } finally {
            g.dispose();
        }
        assertArrayEquals(pixels(old), pixels(render(painter, bounds, 1)));
    }

    @Test
    void remoteSeaInMixedWorldAndWorldOwnersHaveExactRegionalOrder() {
        var builder = RiverCases.mixed();
        for (int y = 3; y < 7; y++) {
            for (int x = 3; x < 7; x++) {
                builder.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var geometry = RiverCases.geometry(builder.build());
        var landscape = new RiverLandscapeField(geometry);
        var painter = new RiverStreaks(landscape);
        var bounds = new Rectangle(3 * 36 - 15, 3 * 36 - 15, 180, 180);
        var remote = render(painter, bounds, 1);
        for (int pixel : pixels(remote)) {
            assertEquals(0xff000000 | GROUND, pixel);
        }
        var full = new ShorePlan(400, 300, 1200, 800);
        var cut = new ShorePlan(520, 500, 720, 740);
        var global = marks(painter, landscape, full, cut);
        assertTrue(!global.isEmpty());
        assertEquals(global, marks(painter, landscape, cut, cut));
    }

    @Test
    void wholeMarkBeyondOrdinaryHaloUsesIndependentRegionAndSameSamples() {
        var builder = new WorldMapBuilder(64);
        for (int y = 4; y < 10; y++) {
            for (int x = 4; x < 10; x++) {
                builder.terrain(new Cell(x, y), Terrain.WATER);
            }
        }
        var landscape = new RiverLandscapeField(RiverCases.geometry(builder.build()));
        var painter = new RiverStreaks(landscape);
        var narrow = painter.plan(new ShorePlan(270, 250, 272, 252));
        var wide = painter.plan(new ShorePlan(220, 200, 300, 300));
        // Проверка области запроса, не эталон допустимой формы следа:
        // центр оси находится вне обычного ореола малого кадра.
        var shape = new RiverStreakShape(new RiverStreakPoint(232, 250, 23.5, 1, 0),
                new RiverStreakPoint(250, 250, 23.5, 1, 0),
                new RiverStreakPoint(260, 250, 23.5, 1, 0),
                new RiverStreakPoint(270, 250, 23.5, 1, 0));
        var a = new RiverStreakFields(landscape, narrow).source(shape);
        var b = new RiverStreakFields(landscape, wide).source(shape);
        assertEquals(b.at(232, 250), a.at(232, 250));
        assertEquals(b.at(270, 250), a.at(270, 250));
    }

    private static List<RiverStreakMark> marks(RiverStreaks painter, RiverLandscapeField landscape,
                                             ShorePlan visible, ShorePlan crop) {
        var plan = painter.plan(visible);
        var field = new RiverStreakFields(landscape, plan);
        var result = new ArrayList<RiverStreakMark>();
        for (var band : RiverStreakBand.values()) {
            painter.visit(plan, field, band, mark -> {
                if (mark.bounds().intersects(crop)) {
                    result.add(mark);
                }
            });
        }
        return result;
    }

    @Test
    void cooperativeCancellationAfterFirstActualMarkAndSameRegionReopens() {
        var landscape = new RiverLandscapeField(RiverCases.geometry(RiverCases.reference(0)));
        var painter = new RiverStreaks(landscape);
        var visible = new ShorePlan(0, 0, 577, 361);
        var plan = painter.plan(visible);
        var field = new RiverStreakFields(landscape, plan);
        try {
            assertThrows(CancellationException.class, () ->
                    painter.visit(plan, field, RiverStreakBand.DARK, mark -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
        var resumed = new ArrayList<RiverStreakMark>();
        painter.visit(plan, field, RiverStreakBand.DARK, resumed::add);
        assertEquals(marks(painter, landscape, visible, visible).stream()
                .filter(mark -> mark.band() == RiverStreakBand.DARK).toList(), resumed);
    }

    private static BufferedImage render(RiverStreaks painter, Rectangle bounds, double scale) {
        var target = image(bounds);
        var g = target.createGraphics();
        try {
            configure(g, bounds, scale);
            painter.draw(g, painter.plan(plan(bounds, scale)));
        } finally {
            g.dispose();
        }
        return target;
    }

    private static BufferedImage image(Rectangle bounds) {
        return new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_ARGB_PRE);
    }

    private static ShorePlan plan(Rectangle bounds, double scale) {
        // Ореол не привязан к размерам тестового кадра, ровно как в растеризаторе.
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
        pen.scale(scale * 36, scale * 36);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
