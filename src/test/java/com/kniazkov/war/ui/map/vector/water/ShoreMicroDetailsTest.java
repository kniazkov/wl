package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Строгая маска, тонкая пена, канонические владельцы и резерв второго цикла. */
class ShoreMicroDetailsTest {
    private static final int BACKGROUND = 0xff70a649;
    private static final ShorePlan REGION = new ShorePlan(0, 0, 577, 361);
    private static final int SEED = 84615;

    @Test
    void allFourKindsIslandNarrowChannelMouthAndBothSidesRenderWithThinFoam() {
        var line = new Shoreline(source(), SEED);
        var artist = new ShoreMicroDetails(line, SEED, true);
        var field = new ShoreDetailField(REGION, line);
        for (var band : MicroDetailBand.values()) {
            var actual = new ArrayList<MicroDetailMark>();
            artist.visit(field, band, actual::add);
            assertFalse(actual.isEmpty(), band.name());
            assertEquals(expected(field, band, line), actual, band.name());
            assertTrue(actual.stream().allMatch(mark -> field.riverFree(mark.footprint())));
        }
        verifySide(line, artist, ShoreField.Side.WATER);
        verifySide(line, artist, ShoreField.Side.LAND);
        // Отдельно проверяем near-foam, чтобы ошибочное подавление
        // всех тонких фигур не скрылось за более далёкими деталями.
        var foam = image();
        render(foam, line, artist, MicroDetailBand.FOAM_NEAR);
        assertTrue(changedPixels(foam, field, ShoreField.Side.WATER) > 0);
    }

    @Test
    void noWaterAndAllWaterHaveNoCompoundMarks() {
        var dry = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.HILLS), SEED);
        var sea = new Shoreline(new ShoreSource(16, 10, (x, y) -> Terrain.WATER), SEED);
        var dryArtist = new ShoreMicroDetails(dry, SEED, false);
        assertEquals(0, dryArtist.scratchBytes(new ShoreDetailPlan(REGION), new RasterScale(1, 1)));
        for (var line : List.of(dry, sea)) {
            var artist = new ShoreMicroDetails(line, SEED, true);
            var field = new ShoreDetailField(REGION, line);
            for (var band : MicroDetailBand.values()) {
                var marks = new ArrayList<MicroDetailMark>();
                artist.visit(field, band, marks::add);
                assertTrue(marks.isEmpty());
            }
        }
    }

    @Test
    void everyPerOwnerPathFitsEightCommandsAndFullFootprintAtWorstWeights() {
        var noise = new ShoreNoise(SEED);
        var counts = new EnumMap<MicroDetailBand, Integer>(MicroDetailBand.class);
        var marks = new ArrayList<MicroDetailMark>();
        for (float d : new float[]{-8, -1, 1, 2.9f, 4, 9, 19}) {
            var samples = new MicroDetailSamples((x, y) -> d, (x, y) -> .3f,
                    (x, y) -> 1, (x, y) -> 1, (x, y) -> 1);
            var generator = new MicroDetailGenerator(samples, noise, marks::add);
            for (int n = 0; n < 1000; n++) {
                marks.clear();
                counts.clear();
                generator.trial(100, 100, WaveRandom.forTrial(SEED, 100, 100, n));
                verifyExtentAndCapacity(marks, counts);
            }
        }
    }

    @Test
    void midStreamCancellationStopsBeforeAnotherRow() {
        var line = new Shoreline(source(), SEED);
        var artist = new ShoreMicroDetails(line, SEED, true);
        var field = new ShoreDetailField(REGION, line);
        try {
            assertThrows(CancellationException.class, () -> artist.visit(field, MicroDetailBand.FOAM_NEAR,
                    mark -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
    }

    private static void verifyExtentAndCapacity(List<MicroDetailMark> marks, EnumMap<MicroDetailBand, Integer> counts) {
        for (var mark : marks) {
            counts.merge(mark.band(), 1, Integer::sum);
            var footprint = mark.footprint();
            assertTrue(footprint.left() >= 84 && footprint.right() <= 117);
            assertTrue(footprint.top() >= 84 && footprint.bottom() <= 117);
        }
        for (var band : counts.keySet()) {
            var path = new ShoreDetailPath(1);
            for (var mark : marks) {
                if (mark.band() == band) {
                    mark.append(path);
                }
            }
            assertTrue(counts.get(band) <= 2);
        }
    }

    private static List<MicroDetailMark> expected(ShoreDetailField field, MicroDetailBand band, Shoreline line) {
        var marks = new ArrayList<MicroDetailMark>();
        var generator = new MicroDetailGenerator(MicroDetailSamples.of(field), line.noise(), mark -> {
            if (mark.band() == band && field.riverFree(mark.footprint())) {
                marks.add(mark);
            }
        });
        // Независимый обход владельцев всей видимой сцены в row-major.
        for (int y = 0; y < 360; y++) {
            for (int x = 0; x < 576; x++) {
                generator.trial(x, y, WaveRandom.forTrial(SEED, x, y, 300));
            }
        }
        return marks;
    }

    private static void verifySide(Shoreline line, ShoreMicroDetails artist, ShoreField.Side side) {
        var image = image();
        var pen = image.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.scale(3, 3);
            new ShoreDetailRenderer(line).draw(pen, new ShoreDetailPlan(REGION), (field, actual, canvas) -> {
                if (side == actual) {
                    for (var band : MicroDetailBand.values()) {
                        if (band.side() == side) {
                            canvas.compound(band.color(), band.opacity(), path ->
                                    artist.visit(field, band, mark -> mark.append(path)));
                        }
                    }
                }
            });
        } finally {
            pen.dispose();
        }
        assertTrue(changedPixels(image, new ShoreDetailField(REGION, line), side) > 0);
    }

    private static void render(BufferedImage image, Shoreline line, ShoreMicroDetails artist, MicroDetailBand band) {
        var pen = image.createGraphics();
        try {
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.scale(3, 3);
            new ShoreDetailRenderer(line).draw(pen, new ShoreDetailPlan(REGION), (field, side, canvas) -> {
                if (side == band.side()) {
                    canvas.compound(band.color(), band.opacity(), path ->
                            artist.visit(field, band, mark -> mark.append(path)));
                }
            });
        } finally {
            pen.dispose();
        }
    }

    private static BufferedImage image() {
        var image = new BufferedImage(576 * 3, 360 * 3, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setColor(new Color(BACKGROUND));
            g.fillRect(0, 0, image.getWidth(), image.getHeight());
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int changedPixels(BufferedImage image, ShoreDetailField field, ShoreField.Side side) {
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
        return changed;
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
