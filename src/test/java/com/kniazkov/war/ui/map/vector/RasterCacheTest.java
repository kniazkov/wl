package com.kniazkov.war.ui.map.vector;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class RasterCacheTest {
    private static final RasterScale SCALE = new RasterScale(1, 1);
    private static final String VARIANT = "test";

    @Test
    void evictsOldestAccessedBlockAndRebuildsExactly() {
        var scene = RasterFixture.scene(64);
        var calls = new AtomicInteger();
        var renderer = new BlockRasterizer(scene, (g, geometry, area, figures) -> {
            calls.incrementAndGet();
            RasterFixture.draw(g, geometry, area, figures);
        }, RasterPadding.DEFAULT);
        var plan = renderer.plan(0, 0, SCALE);
        long bytes = plan.interior().bytes();
        var cache = new RasterCache(plan.pixelBytes() + 2 * bytes);
        var first = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        var second = new RasterKey(scene, VARIANT, SCALE, 1, 0);
        var third = new RasterKey(scene, VARIANT, SCALE, 2, 0);
        var fourth = new RasterKey(scene, VARIANT, SCALE, 3, 0);
        build(cache, renderer, first);
        var old = build(cache, renderer, second);
        assertEquals(bytes, (long) pixels(old).length * 4);
        build(cache, renderer, third);
        assertEquals(3, calls.get());
        assertSame(old, cache.find(second).orElseThrow());
        assertSame(old, cache.find(second).orElseThrow());
        assertEquals(3, calls.get());
        build(cache, renderer, fourth);
        assertTrue(cache.find(first).isEmpty());
        assertSame(old, cache.find(second).orElseThrow());
        build(cache, renderer, first);
        assertTrue(cache.find(third).isEmpty());
        assertTrue(cache.find(fourth).isPresent());
        build(cache, renderer, third);
        assertTrue(cache.find(second).isEmpty());
        var again = build(cache, renderer, second);
        assertArrayEquals(pixels(old), pixels(again));
        assertEquals(7, calls.get());
        assertEquals(3 * bytes, cache.usedBytes());
        assertEquals(0, cache.reservedBytes());
    }

    @Test
    void reservesBothBuffersUntilActualExitEvenAfterCancellation() {
        var scene = RasterFixture.scene(64);
        var renderer = renderer(scene);
        var plan = renderer.plan(0, 0, SCALE);
        var cache = new RasterCache(2 * plan.pixelBytes());
        var first = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        var second = new RasterKey(scene, VARIANT, SCALE, 1, 0);
        var third = new RasterKey(scene, VARIANT, SCALE, 2, 0);
        var a = cache.reserve(first, plan).orElseThrow();
        assertTrue(cache.reserve(first, plan).isEmpty());
        var b = cache.reserve(second, renderer.plan(1, 0, SCALE)).orElseThrow();
        assertEquals(cache.budget(), cache.usedBytes());
        cache.cancel(a);
        assertEquals(2, cache.workerCount());
        assertTrue(cache.reserve(third, renderer.plan(2, 0, SCALE)).isEmpty());
        assertFalse(cache.complete(a, renderer.rasterize(0, 0, SCALE)));
        assertEquals(plan.pixelBytes(), cache.reservedBytes());
        assertTrue(cache.find(first).isEmpty());
        assertTrue(cache.complete(b, renderer.rasterize(1, 0, SCALE)));
        assertEquals(plan.interior().bytes(), cache.usedBytes());
        assertFalse(cache.complete(b, renderer.rasterize(1, 0, SCALE)));
        cache.abort(b);
        assertEquals(plan.interior().bytes(), cache.usedBytes());
    }

    @Test
    void invalidatesOldSceneWithoutReleasingItsLiveReservation() {
        var scene = RasterFixture.scene(64);
        var other = RasterFixture.scene(64);
        var renderer = renderer(scene);
        var key = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        var next = new RasterKey(other, VARIANT, SCALE, 0, 0);
        var plan = renderer.plan(0, 0, SCALE);
        var cache = new RasterCache(3 * plan.pixelBytes());
        var old = cache.reserve(key, plan).orElseThrow();
        cache.invalidate();
        assertEquals(plan.pixelBytes(), cache.usedBytes());
        var different = new BlockRasterizer(other, (g, geometry, area, figures) -> {
            g.setColor(Color.RED);
            g.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
        }, RasterPadding.DEFAULT);
        var fresh = build(cache, different, next);
        var replacement = build(cache, renderer, key);
        assertFalse(cache.complete(old, renderer.rasterize(0, 0, SCALE)));
        assertSame(fresh, cache.find(next).orElseThrow());
        assertEquals(Color.RED.getRGB(), fresh.image().getRGB(0, 0));
        assertNotEquals(fresh.image().getRGB(0, 0), replacement.image().getRGB(0, 0));
        assertSame(replacement, cache.find(key).orElseThrow());
        cache.invalidate();
        assertEquals(0, cache.usedBytes());
        assertEquals(0, cache.readyCount());
        assertEquals(0, cache.workerCount());
    }

    @Test
    void keyIncludesIdentityVariantScaleAndCoordinates() {
        var scene = RasterFixture.scene(64);
        var key = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        assertEquals(key, new RasterKey(scene, VARIANT, SCALE, 0, 0));
        assertNotEquals(key, new RasterKey(RasterFixture.scene(64), VARIANT, SCALE, 0, 0));
        assertNotEquals(key, new RasterKey(scene, "other", SCALE, 0, 0));
        assertNotEquals(key, new RasterKey(scene, VARIANT, new RasterScale(1.25, 1.25), 0, 0));
        assertNotEquals(key, new RasterKey(scene, VARIANT, SCALE, 1, 0));
        assertNotEquals(key, new RasterKey(scene, VARIANT, SCALE, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new RasterKey(scene, VARIANT, SCALE, 4, 0));
        assertThrows(IllegalArgumentException.class, () -> new RasterKey(scene, "", SCALE, 0, 0));
    }

    @Test
    void rejectsOversizeAndOverflowWithoutEvictionOrAccountingChange() {
        var scene = RasterFixture.scene(64);
        var renderer = renderer(scene);
        var plan = renderer.plan(0, 0, SCALE);
        var key = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        var tiny = new RasterCache(plan.pixelBytes() - 1);
        assertTrue(tiny.reserve(key, plan).isEmpty());
        assertEquals(0, tiny.usedBytes());
        assertThrows(IllegalArgumentException.class, () -> new RasterCache(0));
        var cache = new RasterCache(Long.MAX_VALUE);
        var block = build(cache, renderer, key);
        var next = new RasterKey(scene, VARIANT, SCALE, 1, 0);
        var giant = new DeviceBounds(0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
        var impossible = new RasterPlan(next.bounds(), giant, giant.world(SCALE));
        assertThrows(ArithmeticException.class, () -> cache.reserve(next, impossible));
        assertThrows(IllegalArgumentException.class, () -> cache.reserve(next, plan));
        assertSame(block, cache.find(key).orElseThrow());
        assertEquals(block.bounds().bytes(), cache.usedBytes());
    }

    @Test
    void failedResultAndForeignTokenDoNotLeakCapacity() {
        var scene = RasterFixture.scene(64);
        var renderer = renderer(scene);
        var plan = renderer.plan(0, 0, SCALE);
        var key = new RasterKey(scene, VARIANT, SCALE, 0, 0);
        var cache = new RasterCache(plan.pixelBytes());
        var token = cache.reserve(key, plan).orElseThrow();
        var foreign = new RasterCache(plan.pixelBytes());
        assertFalse(foreign.complete(token, renderer.rasterize(0, 0, SCALE)));
        foreign.abort(token);
        assertEquals(plan.pixelBytes(), cache.usedBytes());
        var bounds = plan.interior();
        var oversized = new BufferedImage(bounds.width() + 1, bounds.height(), BufferedImage.TYPE_INT_ARGB_PRE);
        var sub = oversized.getSubimage(0, 0, bounds.width(), bounds.height());
        var wrong = new RasterBlock(SCALE, bounds, sub);
        assertThrows(IllegalArgumentException.class, () -> cache.complete(token, wrong));
        assertEquals(0, cache.usedBytes());
        var failed = cache.reserve(key, plan).orElseThrow();
        cache.abort(failed);
        assertFalse(cache.complete(failed, renderer.rasterize(0, 0, SCALE)));
        build(cache, renderer, key);
        assertEquals(bounds.bytes(), cache.usedBytes());
    }

    private static BlockRasterizer renderer(VectorScene scene) {
        return new BlockRasterizer(scene, RasterFixture::draw, RasterPadding.DEFAULT);
    }

    private static RasterBlock build(RasterCache cache, BlockRasterizer renderer, RasterKey key) {
        var plan = renderer.plan(key.column(), key.row(), key.scale());
        var token = cache.reserve(key, plan).orElseThrow();
        var block = renderer.rasterize(key.column(), key.row(), key.scale());
        assertTrue(cache.complete(token, block));
        assertTrue(cache.usedBytes() <= cache.budget());
        return block;
    }

    private static int[] pixels(RasterBlock block) {
        return ((DataBufferInt) block.image().getRaster().getDataBuffer()).getData();
    }
}
