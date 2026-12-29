package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Полный геометрический охват, сортировка, маска и отмена последней фазы берега. */
class ShoreStonesTest {
    private static final int BACKGROUND = 0xff70a649;
    private static final ShorePlan REGION = new ShorePlan(0, 0, 577, 361);
    private static final int SEED = 84615;

    @Test
    void boundedRowSortMatchesStableGlobalOrderIncludingTiesAndEnds() {
        var row = new StoneRow(4);
        var actual = new ArrayList<StoneCandidate>();
        var original = new ArrayList<StoneCandidate>();
        for (int y = -2; y <= 2; y++) {
            var trial = List.of(stone(0, y, .499999999), stone(1, y, -.5),
                    stone(2, y, -.5), stone(3, y, 0));
            original.addAll(trial);
            trial.forEach(row::add);
            row.drain(y, actual::add);
        }
        original.sort(Comparator.comparingDouble(StoneCandidate::y));
        assertEquals(original, actual);
        assertEquals(160, StoneRow.bytes(4));
        for (int x = 0; x < 4; x++) {
            row.add(stone(x, 3, 0));
        }
        assertThrows(IllegalStateException.class, () -> row.add(stone(4, 3, 0)));
    }

    @Test
    void fullFootprintAndSinglePathCapacityAtMaximumRadiusAllVariations() {
        for (int n = 0; n < 1000; n++) {
            for (double d : new double[]{-2, 2}) {
                var candidate = new StoneCandidate(100, 100, 100.49, 99.5, 6.19, d);
                var shape = StoneShape.of(candidate, WaveRandom.forTrial(SEED, 100, 100, n));
                var rect = shape.footprint();
                assertTrue(rect.left() >= 80 && rect.right() <= 121);
                assertTrue(rect.top() >= 80 && rect.bottom() <= 121);
                assertEquals(d > 0 ? 5 : 4, shape.faces().size());
                for (var face : shape.faces()) {
                    face.append(new ShoreDetailPath(1));
                    for (var p : face.points()) {
                        assertTrue(p.x() / 10.0 >= rect.left() + 4);
                        assertTrue(p.x() / 10.0 <= rect.right() - 4);
                        assertTrue(p.y() / 10.0 >= rect.top() + 4);
                        assertTrue(p.y() / 10.0 <= rect.bottom() - 4);
                    }
                }
            }
        }
    }

    @Test
    void actualFourShoreTypesIslandChannelMouthAndBothSidesMatchStableFullSort() {
        var line = new Shoreline(source(), SEED);
        var artist = new ShoreStones(line, SEED, true);
        var field = new ShoreDetailField(REGION, line);
        for (var side : List.of(ShoreField.Side.LAND, ShoreField.Side.WATER)) {
            var actual = new ArrayList<StoneShape>();
            artist.visit(field, side, actual::add);
            assertFalse(actual.isEmpty());
            assertEquals(expected(field, side, line), actual);
            assertTrue(actual.stream().allMatch(stone -> field.riverFree(stone.footprint())));
            verifySide(line, side);
        }
    }

    @Test
    void dryAndAllWaterDoNotDrawStones() {
        var dry = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.HILLS), SEED);
        var sea = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.WATER), SEED);
        var dryArtist = new ShoreStones(dry, SEED, false);
        assertEquals(0, dryArtist.scratchBytes(new ShoreDetailPlan(REGION), new RasterScale(1, 1)));
        for (var line : List.of(dry, sea)) {
            var artist = new ShoreStones(line, SEED, true);
            var field = new ShoreDetailField(REGION, line);
            for (var side : List.of(ShoreField.Side.LAND, ShoreField.Side.WATER)) {
                var stones = new ArrayList<StoneShape>();
                artist.visit(field, side, stones::add);
                assertTrue(stones.isEmpty());
            }
        }
    }

    @Test
    void cancellationAbortsDuringSortedRow() {
        var line = new Shoreline(source(), SEED);
        var artist = new ShoreStones(line, SEED, true);
        var field = new ShoreDetailField(REGION, line);
        try {
            assertThrows(CancellationException.class, () -> artist.visit(field, ShoreField.Side.LAND,
                    stone -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
    }

    private static StoneCandidate stone(int x, int y, double jitter) {
        return new StoneCandidate(x, y, x, y + jitter, 1, 2);
    }

    private static List<StoneShape> expected(ShoreDetailField field, ShoreField.Side side, Shoreline line) {
        var candidates = new ArrayList<StoneCandidate>();
        var generator = new MicroDetailGenerator(MicroDetailSamples.of(field), line.noise(), mark -> { },
                candidates::add);
        for (int y = 0; y < 360; y++) {
            for (int x = 0; x < 576; x++) {
                generator.trial(x, y, WaveRandom.forTrial(SEED, x, y, 300));
            }
        }
        return candidates.stream().filter(s -> side == (s.distance() > 0
                        ? ShoreField.Side.WATER : s.distance() < 0 ? ShoreField.Side.LAND : ShoreField.Side.EDGE))
                .sorted(Comparator.comparingDouble(StoneCandidate::y))
                .map(s -> StoneShape.of(s, WaveRandom.forTrial(SEED, s.column(), s.row(), 301)))
                .filter(s -> field.riverFree(s.footprint())).toList();
    }

    private static void verifySide(Shoreline line, ShoreField.Side side) {
        var image = new BufferedImage(576 * 3, 360 * 3, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.setColor(new Color(BACKGROUND));
            pen.fillRect(0, 0, image.getWidth(), image.getHeight());
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.scale(3, 3);
            var artist = new ShoreStones(line, SEED, true);
            new ShoreDetailRenderer(line).draw(pen, new ShoreDetailPlan(REGION), (field, actual, canvas) -> {
                if (side == actual) {
                    artist.visit(field, side, stone -> {
                        for (var face : stone.faces()) {
                            canvas.single(face.color(), face.opacity(), face::append);
                        }
                    });
                }
            });
        } finally {
            pen.dispose();
        }
        var field = new ShoreDetailField(REGION, line);
        int changed = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != BACKGROUND) {
                    double u = (x + .5) / 3;
                    double v = (y + .5) / 3;
                    assertEquals(side, field.shore().side(u, v));
                    assertFalse(field.river(u, v));
                    changed++;
                }
            }
        }
        assertTrue(changed > 0);
    }

    private static ShoreSource source() {
        return new ShoreSource(16, 10, (x, y) -> {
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
    }
}
