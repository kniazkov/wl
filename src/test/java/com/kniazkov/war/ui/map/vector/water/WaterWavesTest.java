package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Мировое владение, полный охват и независимость запросов от порядка. */
class WaterWavesTest {
    @Test
    void ownerTrialDensityExactOnEveryAlignedAndShiftedSixteenByTenChart() {
        for (int offset : List.of(0, 7, 31, 128)) {
            int crests = 0;
            int clusters = 0;
            for (int y = offset; y < offset + 10; y++) {
                for (int x = offset; x < offset + 16; x++) {
                    crests += WaterWaves.crestTrials(x, y);
                    clusters += WaterWaves.clusterTrials(x, y);
                }
            }
            assertEquals(8300, crests);
            assertEquals(450, clusters);
        }
    }

    @Test
    void productionThreeChartsKeepMeasuredDensityAndEveryOriginalPaletteGroup() {
        var expected = List.of(List.of(1328, 1490, 305, 312, 149, 891),
                List.of(689, 780, 158, 151, 75, 444), List.of(2321, 2558, 550, 542, 251, 1522));
        for (int mode = 0; mode < expected.size(); mode++) {
            int seed = 84615 + 375 * mode;
            var line = new Shoreline(ShoreOracleFixtures.cases().get(mode).source(), seed);
            var waves = new WaterWaves(line, seed, true);
            var plan = new WaterWavePlan(new ShorePlan(-4, -4, 581, 365));
            var field = line.sample(plan.field());
            var counts = new ArrayList<Integer>();
            for (var band : WaveBand.values()) {
                counts.add(marks(waves, plan, field, band).size());
            }
            assertEquals(expected.get(mode), counts);
        }
    }

    @Test
    void allActualAcceptedMarksAreWaterIncludingFullAntialiasFootprintAndNoRiver() {
        var source = new ShoreSource(8, 8, (x, y) -> {
            if (x == 7 && y == 3) {
                return Terrain.RIVER;
            }
            return (x == 3 && y == 2 || y < 2 || y > 4) ? Terrain.PLAIN : Terrain.WATER;
        });
        var line = new Shoreline(source, 84615);
        var waves = new WaterWaves(line, 88761, true);
        var whole = new WaterWavePlan(new ShorePlan(-4, -4, 290, 290));
        var field = line.sample(whole.field());
        int all = 0;
        for (var band : WaveBand.values()) {
            var marks = marks(waves, whole, field, band);
            all += marks.size();
            assertFalse(marks.isEmpty());
            assertEquals(marks, marks(waves, whole, field, band));
            for (var mark : marks) {
                var f = mark.footprint();
                for (int y = f.top(); y <= f.bottom(); y++) {
                    for (int x = f.left(); x <= f.right(); x++) {
                        assertTrue(field.distance(x, y) > 0);
                        assertFalse(source.terrain(Math.floorDiv(x, 36), Math.floorDiv(y, 36)) == Terrain.RIVER);
                    }
                }
            }
            compareCrops(waves, line, marks, whole, band);
        }
        assertTrue(all > 500);
    }

    private static void compareCrops(WaterWaves waves, Shoreline line, List<WaveMark> marks,
                                     WaterWavePlan whole, WaveBand band) {
        var v = whole.visible();
        int cx = 127;
        int cy = 145;
        var parts = List.of(new ShorePlan(v.left(), v.top(), cx, cy),
                new ShorePlan(cx, v.top(), v.right(), cy), new ShorePlan(v.left(), cy, cx, v.bottom()),
                new ShorePlan(cx, cy, v.right(), v.bottom()));
        var seen = new HashSet<WaveMark>();
        for (var part : parts.reversed()) {
            var plan = new WaterWavePlan(part);
            var actual = marks(waves, plan, line.sample(plan.field()), band);
            assertEquals(marks.stream().filter(mark -> mark.footprint().intersects(part)).toList(), actual);
            seen.addAll(actual);
        }
        assertEquals(new HashSet<>(marks), seen);
    }

    @Test
    void noWaterNoPixelsAllWaterHasMarksAndCancellationThrows() {
        var map = new WorldMapBuilder(64).terrain(new Cell(1, 1), Terrain.RIVER).build();
        var waves = new WaterWaves(new WaterTopology(new LandscapeGeometry(map)));
        var plan = waves.plan(new WorldBounds(-1, -1, 3, 3));
        assertEquals(0, waves.scratchBytes(plan));
        var image = new BufferedImage(108, 108, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.scale(36, 36);
            var transform = g.getTransform();
            waves.draw(g, plan);
            assertEquals(0, image.getRGB(40, 40));
            assertEquals(transform, g.getTransform());
            var line = new Shoreline(new ShoreSource(8, 8, (x, y) -> Terrain.WATER), 84615);
            var sea = new WaterWaves(line, 1771, true);
            sea.draw(g, plan);
            assertTrue(java.util.Arrays.stream(image.getRGB(0, 0, 108, 108, null, 0, 108))
                    .anyMatch(pixel -> pixel != 0));
            Thread.currentThread().interrupt();
            try {
                assertThrows(CancellationException.class, () -> sea.draw(g, plan));
            } finally {
                Thread.interrupted();
            }
        } finally {
            g.dispose();
        }
    }

    @Test
    void cancellationInsideAcceptedOwnerTraversalNeverFinishesPartialLayerAndRepeatRecovers() {
        var line = new Shoreline(new ShoreSource(4, 4, (x, y) -> Terrain.WATER), 84615);
        var waves = new WaterWaves(line, 1771, true);
        var plan = new WaterWavePlan(new ShorePlan(0, 0, 144, 144));
        var field = line.sample(plan.field());
        var count = new AtomicInteger();
        try {
            assertThrows(CancellationException.class, () -> waves.visit(plan, field, WaveBand.DARK, mark -> {
                if (count.incrementAndGet() == 1) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertTrue(count.get() > 0);
        } finally {
            Thread.interrupted();
        }
        var complete = marks(waves, plan, field, WaveBand.DARK);
        assertTrue(complete.size() > count.get());
        assertEquals(complete, marks(waves, plan, field, WaveBand.DARK));
    }

    @Test
    void relativeRoundedQuadraticHasFullCoverageAndCompoundAlphaAppliedOnce() {
        var mark = WaveMark.of(WaveBand.LIGHT, -1.36, 2.34, 10.2, 1.03, 1.275);
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO);
        mark.append(path);
        var single = fill(path);
        mark.append(path);
        assertArrayEquals(single, fill(path));
        var footprint = mark.footprint();
        assertTrue(footprint.left() <= path.getBounds2D().getMinX() - 4);
        assertTrue(footprint.top() <= path.getBounds2D().getMinY() - 4);
        assertTrue(footprint.right() >= path.getBounds2D().getMaxX() + 4);
        assertTrue(footprint.bottom() >= path.getBounds2D().getMaxY() + 4);
    }

    private static int[] fill(Path2D.Float path) {
        var image = new BufferedImage(28, 28, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.translate(6, 6);
            pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            pen.setColor(Color.CYAN);
            pen.setComposite(AlphaComposite.SrcOver.derive(.23f));
            pen.fill(path);
        } finally {
            pen.dispose();
        }
        return image.getRGB(0, 0, 28, 28, null, 0, 28);
    }

    static List<WaveMark> marks(WaterWaves waves, WaterWavePlan plan, ShoreField field, WaveBand band) {
        var result = new ArrayList<WaveMark>();
        waves.visit(plan, field, band, result::add);
        return List.copyOf(result);
    }
}
