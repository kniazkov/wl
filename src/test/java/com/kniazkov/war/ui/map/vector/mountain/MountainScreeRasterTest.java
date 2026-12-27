package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterBlock;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterKey;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.ScenePainter;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainScreeRasterTest {
    @Test
    void twoActualBlocksAndIndependentOnePassAreIdenticalIncludingSeamAndReverse() {
        var terrain = terrain();
        var scene = new VectorScene(terrain.geometry(), List.of());
        var painter = new Painter(terrain);
        var renderer = new BlockRasterizer(scene, painter, RasterPadding.DEFAULT);
        for (double ratio : List.of(.25, .5, .75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0)) {
            var scale = new RasterScale(ratio, ratio);
            var a = renderer.rasterize(0, 1, scale);
            var b = renderer.rasterize(1, 1, scale);
            var expected = reference(painter, terrain.geometry(), scale, a.bounds(), b.bounds());
            assertCrop(expected, a, 0);
            assertCrop(expected, b, a.image().getWidth());
            assertArrayEquals(pixels(b.image()), pixels(renderer.rasterize(1, 1, scale).image()));
            assertArrayEquals(pixels(a.image()), pixels(renderer.rasterize(0, 1, scale).image()));
            assertTrue(java.util.Arrays.stream(pixels(expected)).anyMatch(p -> p != 0));
        }
    }

    private static BufferedImage reference(Painter painter, LandscapeGeometry geometry, RasterScale scale,
                                           DeviceBounds a, DeviceBounds b) {
        var bounds = new DeviceBounds(a.left(), a.top(), b.right(), b.bottom());
        var padded = new DeviceBounds(bounds.left() - 16, bounds.top() - 16,
                bounds.right() + 16, bounds.bottom() + 16);
        var buffer = new BufferedImage(padded.width(), padded.height(), BufferedImage.TYPE_INT_ARGB_PRE);
        var g = buffer.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.translate(-padded.left(), -padded.top());
            g.scale(scale.cellWidth(), scale.cellHeight());
            painter.draw(g, geometry, new WorldBounds(padded.left() / scale.cellWidth(),
                    padded.top() / scale.cellHeight(), padded.right() / scale.cellWidth(),
                    padded.bottom() / scale.cellHeight()), List.of());
        } finally {
            g.dispose();
        }
        return buffer.getSubimage(16, 16, bounds.width(), bounds.height());
    }

    private static void assertCrop(BufferedImage expected, RasterBlock block, int sx) {
        for (int y = 0; y < block.image().getHeight(); y++) {
            for (int x = 0; x < block.image().getWidth(); x++) {
                int wanted = expected.getRGB(sx + x, y);
                int got = block.image().getRGB(x, y);
                if (wanted != got) {
                    assertEquals(wanted, got, "Шов / координаты " + x + " " + y + " " + block.scale());
                }
            }
        }
    }

    @Test
    void realCacheEvictionAndRebuildAndCancel() {
        var terrain = terrain();
        var scene = new VectorScene(terrain.geometry(), List.of());
        var painter = new Painter(terrain);
        var renderer = new BlockRasterizer(scene, painter, RasterPadding.DEFAULT);
        var scale = new RasterScale(1, 1);
        var first = new RasterKey(scene, "scree", scale, 0, 1);
        var second = new RasterKey(scene, "scree", scale, 1, 1);
        var a = renderer.plan(0, 1, scale);
        var b = renderer.plan(1, 1, scale);
        var cache = new RasterCache(Math.max(a.pixelBytes(), b.pixelBytes()));
        var old = renderer.rasterize(0, 1, scale);
        assertTrue(cache.complete(cache.reserve(first, a).orElseThrow(), old));
        assertTrue(cache.complete(cache.reserve(second, b).orElseThrow(), renderer.rasterize(1, 1, scale)));
        assertTrue(cache.find(first).isEmpty());
        var restored = renderer.rasterize(0, 1, scale);
        assertTrue(cache.complete(cache.reserve(first, a).orElseThrow(), restored));
        assertArrayEquals(pixels(old.image()), pixels(restored.image()));
        var request = painter.request(new WorldBounds(15, 15, 17, 17));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> painter.masker.scree().visit(request.plan(),
                    request.mask(), request.contact(), fragment -> { }));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void worldOwnerStreamIsUniqueOrderedAndStableAcrossCrops() {
        var painter = new Painter(terrain());
        var left = painter.fragments(new WorldBounds(14, 14, 16, 18));
        var right = painter.fragments(new WorldBounds(16, 14, 18, 18));
        var both = painter.fragments(new WorldBounds(14, 14, 18, 18));
        var combined = new HashSet<>(left);
        combined.addAll(right);
        assertEquals(combined, new HashSet<>(both));
        assertEquals(both.size(), new HashSet<>(both).size());
        assertTrue(both.size() > 10);
        for (int i = 1; i < both.size(); i++) {
            var a = both.get(i - 1);
            var b = both.get(i);
            assertTrue(a.y() < b.y() || a.y() == b.y() && a.x() < b.x());
        }
        assertEquals(right, painter.fragments(new WorldBounds(16, 14, 18, 18)));
        assertEquals(left, painter.fragments(new WorldBounds(14, 14, 16, 18)));
    }

    @Test
    void highPeakOutsideOwnerAndFragmentOutsideCropStillRenderedExactlyOnce() {
        var cones = List.of(new MountainCone(584, 600, 68.6, 37.3, .4));
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64)
                .terrain(new Cell(16, 16), Terrain.MOUNTAINS).build());
        var domain = new MountainDomain(64, 64);
        var terrain = new MountainTerrain(geometry, List.of());
        var field = new MountainField(domain, cones, new MountainIndex(64, cones), MountainNoise.world());
        var painter = new Painter(field, new MountainMasker(terrain));
        var full = painter.fragments(new WorldBounds(14, 14, 19, 19));
        var crossing = full.stream().filter(f -> f.x() > 576 && f.footprint().left() < f.x())
                .findFirst().orElseThrow();
        var crop = painter.fragments(new WorldBounds(14, 14,
                (crossing.x() - 1) / 36.0, 19));
        assertTrue(crop.contains(crossing));
        assertEquals(1, crop.stream().filter(crossing::equals).count());
        assertTrue(crossing.x() > 16 * 36);
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private static MountainTerrain terrain() {
        var map = new WorldMapBuilder(64);
        for (int y = 15; y <= 17; y++) {
            for (int x = 15; x <= 17; x++) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        return new MountainTerrain(new LandscapeGeometry(map.build()), List.of());
    }

    private static final class Painter implements ScenePainter {
        private final MountainProjector projector;
        private final MountainMasker masker;

        Painter(MountainTerrain terrain) {
            this(new MountainField(terrain), new MountainMasker(terrain));
        }

        Painter(MountainField field, MountainMasker masker) {
            projector = new MountainProjector(field);
            this.masker = masker;
        }

        @Override
        public void draw(Graphics2D pen, LandscapeGeometry geo, WorldBounds area, List<VectorFigure> figures) {
            var request = request(area);
            masker.scree().draw(pen, request.plan(), request.mask(), request.contact());
        }

        @Override
        public long scratchBytes(DeviceBounds padded, WorldBounds area) {
            var plan = new MountainScreePlan(projector.plan(area));
            var mask = plan.contacts().maskPlan();
            return Math.max(projector.scratchBytes(mask), Math.max(MountainMasker.scratchBytes(mask),
                    plan.scratchBytes()));
        }

        Request request(WorldBounds area) {
            var plan = new MountainScreePlan(projector.plan(area));
            var mask = masker.mask(projector.project(plan.contacts().maskPlan()));
            return new Request(plan, mask, masker.contacts().contact(plan.contacts(), mask));
        }

        List<MountainScreeFragment> fragments(WorldBounds area) {
            var request = request(area);
            var result = new ArrayList<MountainScreeFragment>();
            masker.scree().visit(request.plan(), request.mask(), request.contact(), result::add);
            return result;
        }
    }

    private record Request(MountainScreePlan plan, MountainMask mask, MountainContactField contact) {
    }
}
