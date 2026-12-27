package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.BlockPosition;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterBlock;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RasterSource;
import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.SwingRasterFixture.VECTOR;
import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static com.kniazkov.war.ui.map.SwingRasterFixture.eventually;
import static com.kniazkov.war.ui.map.SwingRasterFixture.frame;
import static com.kniazkov.war.ui.map.SwingRasterFixture.same;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingRasterBackgroundTest {
    private static final RasterScale SCALE = new RasterScale(1.25, 1.25);
    private static final BlockPosition FIRST = new BlockPosition(0, 0);
    private static final BlockPosition SECOND = new BlockPosition(1, 0);

    @Test
    void paintsClassicThenPartialAndWarmRastersWithActualClipAndFractionalOsScale() throws Exception {
        var fixture = new SwingRasterFixture(Terrain.FOREST);
        holdAll(fixture);
        var camera = SwingRasterFixture.camera(new Cell(15, 8));
        var source = fixture.source(VECTOR);
        var classic = fixture.classic();
        var reference = fixture.reference(VECTOR);
        var first = reference.rasterize(0, 0, SCALE);
        var second = reference.rasterize(1, 0, SCALE);
        var background = new SwingRasterBackground(RasterCache.DEFAULT_BUDGET, () -> { });
        try {
            var cold = edt(() -> {
                background.show(source, "test", fixture.fallback());
                return frame(background, camera, 2, 0.625);
            });
            same(cold, edt(() -> frame(reference(classic, List.of()), camera, 2, 0.625)));
            assertEquals(Set.of(FIRST, SECOND), Set.of(fixture.started(), fixture.started()));
            fixture.release(FIRST);
            fixture.started(); // Освобождённый слот уже считает соседа, первый растр опубликован.
            same(edt(() -> frame(reference(classic, List.of(first)), camera, 2, 0.625)),
                    edt(() -> frame(background, camera, 2, 0.625)));
            assertEquals(2, fixture.fallbacks());
            fixture.release(SECOND);
            fixture.started();
            var warm = edt(() -> frame(background, camera, 2, 0.625));
            same(edt(() -> frame(reference(null, List.of(first, second)), camera, 2, 0.625)), warm);
            same(warm, edt(() -> frame(background, camera, 2, 0.625)));
            assertEquals(2, fixture.fallbacks());
            assertEquals(1, fixture.prepared());
            assertEquals(4, fixture.paints());
            assertTrue(background.usedBytes() <= RasterCache.DEFAULT_BUDGET);
            assertTrue(background.pendingCount() <= 64);
        } finally {
            close(background, fixture);
        }
    }

    @Test
    void cornersAndUnsupportedTransformUseCorrectGeometryAndFallback() throws Exception {
        var fixture = new SwingRasterFixture(Terrain.HILLS);
        var camera = SwingRasterFixture.camera(new Cell(0, 0));
        var source = fixture.source(VECTOR);
        var classic = fixture.classic();
        var renderer = fixture.reference(VECTOR);
        var background = new SwingRasterBackground(RasterCache.DEFAULT_BUDGET, () -> { });
        try {
            edt(() -> {
                background.show(source, "test", fixture.fallback());
                return frame(background, camera, 2, 0.625);
            });
            eventually(() -> background.activeCount() == 0);
            corners(background, camera, renderer);
            var unsupported = edt(() -> frame(background, camera, 1, 0.2));
            same(edt(() -> frame(reference(classic, List.of()), camera, 1, 0.2)), unsupported);
            assertEquals(0, background.usedBytes());
            assertEquals(1, fixture.prepared());
        } finally {
            close(background, fixture);
        }
    }

    private static void corners(SwingRasterBackground background, Camera camera,
                                BlockRasterizer renderer) throws Exception {
        for (int y : List.of(0, 255)) {
            for (int x : List.of(0, 255)) {
                edt(() -> {
                    camera.navigate(x, y);
                    return frame(background, camera, 2, 0.625);
                });
                eventually(() -> background.activeCount() == 0);
                var block = renderer.rasterize(x == 0 ? 0 : 3, y == 0 ? 0 : 3, SCALE);
                BufferedImage actual = edt(() -> frame(background, camera, 2, 0.625));
                same(edt(() -> frame(reference(null, List.of(block)), camera, 2, 0.625)), actual);
                assertNotEquals(SwingRasterFixture.OUTSIDE.getRGB(), actual.getRGB(1, 1));
                assertNotEquals(SwingRasterFixture.OUTSIDE.getRGB(), actual.getRGB(199, 119));
                assertEquals(SwingRasterFixture.OUTSIDE.getRGB(), actual.getRGB(204, 124));
            }
        }
    }

    @Test
    void delayedOldMapCannotOverwriteNewMapOrRepaintAfterJumpAndClose() throws Exception {
        var old = new SwingRasterFixture(Terrain.FOREST);
        var next = new SwingRasterFixture(Terrain.HILLS);
        holdAll(old);
        var camera = SwingRasterFixture.camera(new Cell(15, 8));
        var count = new AtomicInteger();
        var background = new SwingRasterBackground(RasterCache.DEFAULT_BUDGET, () -> {
            assertTrue(EventQueue.isDispatchThread());
            count.incrementAndGet();
        });
        try {
            startOld(background, old, camera);
            var source = next.source(Color.RED);
            var renderer = next.reference(Color.RED);
            var block = renderer.rasterize(3, 3, SCALE);
            long reserved = background.reservedBytes();
            edt(() -> {
                camera.navigate(255, 255);
                frame(background, camera, 2, 0.625);
                background.show(source, "test", next.fallback());
                return frame(background, camera, 2, 0.625);
            });
            assertEquals(reserved, background.reservedBytes());
            assertEquals(2, background.activeCount());
            old.release(FIRST);
            eventually(() -> background.activeCount() == 1);
            same(edt(() -> frame(reference(null, List.of(block)), camera, 2, 0.625)),
                    edt(() -> frame(background, camera, 2, 0.625)));
            int repaints = edt(count::get);
            old.release(SECOND);
            eventually(() -> background.activeCount() == 0);
            assertEquals(repaints, edt(count::get));
            assertEquals(0, background.reservedBytes());
            assertTrue(repaints > 0);
            reopen(background, next, camera, source);
        } finally {
            close(background, old);
        }
    }

    @Test
    void closingEdtDoesNotWaitOrDeliverLateRepaint() throws Exception {
        var fixture = new SwingRasterFixture(Terrain.HILLS);
        holdAll(fixture);
        var camera = SwingRasterFixture.camera(new Cell(15, 8));
        var calls = new AtomicInteger();
        var background = new SwingRasterBackground(RasterCache.DEFAULT_BUDGET, () -> {
            assertTrue(EventQueue.isDispatchThread());
            calls.incrementAndGet();
        });
        try {
            startOld(background, fixture, camera);
            long reserved = background.reservedBytes();
            assertTrue(reserved > 0);
            int repaints = edt(() -> {
                background.close();
                return calls.get();
            });
            assertEquals(2, background.activeCount());
            assertEquals(reserved, background.usedBytes());
            assertFalse(background.terminated());
            // Очередь Swing обрабатывает следующее событие, хотя оба работника ещё ждут защёлку.
            EventQueue.invokeAndWait(() -> assertEquals(repaints, calls.get()));
            fixture.releaseAll();
            eventually(background::terminated);
            assertEquals(0, background.usedBytes());
            assertEquals(repaints, edt(calls::get));
        } finally {
            close(background, fixture);
        }
    }

    private static void startOld(SwingRasterBackground background, SwingRasterFixture fixture,
                                 Camera camera) throws Exception {
        var source = fixture.source(Color.BLUE);
        edt(() -> {
            background.show(source, "test", fixture.fallback());
            return frame(background, camera, 2, 0.625);
        });
        assertEquals(Set.of(FIRST, SECOND), Set.of(fixture.started(), fixture.started()));
    }

    private static void reopen(SwingRasterBackground background, SwingRasterFixture next,
                               Camera camera, RasterSource source) throws Exception {
        edt(() -> {
            background.clear();
            background.show(source, "new", next.fallback());
            return frame(background, camera, 2, 0.75);
        });
        eventually(() -> background.activeCount() == 0);
        var block = next.reference(Color.RED).rasterize(3, 3, new RasterScale(1.5, 1.5));
        same(edt(() -> frame(reference(null, List.of(block)), camera, 2, 0.75)),
                edt(() -> frame(background, camera, 2, 0.75)));
        assertEquals(2, next.prepared());
    }

    private static void holdAll(SwingRasterFixture fixture) {
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                fixture.hold(new BlockPosition(x, y));
            }
        }
    }

    private static MapBackground reference(MapBackground classic, List<RasterBlock> blocks) {
        return (pen, area) -> {
            if (classic != null) {
                var g = (Graphics2D) pen.create();
                try {
                    classic.draw(g, new Rectangle(area));
                } finally {
                    g.dispose();
                }
            }
            blocks.forEach(block -> block.draw(pen));
        };
    }

    private static void close(SwingRasterBackground background, SwingRasterFixture fixture) throws Exception {
        EventQueue.invokeAndWait(background::close);
        fixture.releaseAll();
        eventually(background::terminated);
        assertEquals(0, background.usedBytes());
        assertFalse(EventQueue.isDispatchThread());
    }
}
