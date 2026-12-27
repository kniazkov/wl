package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RoadLine;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainContactTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void exactAsymmetricHaloAndMaxNotAccumulation() {
        var output = new MountainProjectionPlan(100, 100, 112, 112, 1);
        var plan = new MountainContactPlan(output);
        assertEquals(new MountainProjectionPlan(87, 90, 118, 113, 1), plan.maskPlan());
        var masker = flatMasker();
        var a = new Cell(100, 100);
        var b = new Cell(101, 100);
        var one = masker.contacts().contact(plan, synthetic(plan.maskPlan(), List.of(a)));
        var two = masker.contacts().contact(plan, synthetic(plan.maskPlan(), List.of(b)));
        var both = masker.contacts().contact(plan, synthetic(plan.maskPlan(), List.of(a, b)));
        for (int y = 100; y < 112; y++) {
            for (int x = 100; x < 112; x++) {
                // Оба источника имеют одинаковый drop; сначала максимум, затем общий шум.
                assertEquals(Math.max(one.shadow(x, y), two.shadow(x, y)), both.shadow(x, y));
                assertEquals(Math.max(one.toe(x, y), two.toe(x, y)), both.toe(x, y));
            }
        }
        assertEquals(1, both.shadow(102, 101));
        assertTrue(both.toe(100, 100) > .5);
        assertThrows(IllegalArgumentException.class,
                () -> masker.contacts().contact(plan, synthetic(output, List.of(a, b))));
    }

    private static MountainMasker flatMasker() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        return new MountainMasker(new MountainTerrain(geometry, List.of()));
    }

    private static MountainMask synthetic(MountainProjectionPlan plan, List<Cell> points) {
        var buffer = new MountainMask.Buffer(plan);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                buffer.write(plan.index(x, y), points.contains(new Cell(x, y)) ? 2 : -50, 0);
            }
        }
        return buffer.publish();
    }

    @Test
    void realWorldRidgesAcrossSeamAgreeWithUnionAtNineScalesAndReverse() {
        var world = world();
        var terrain = new MountainTerrain(world, roads());
        var projector = new MountainProjector(new MountainField(terrain));
        var masker = new MountainMasker(terrain);
        var renderer = new BlockRasterizer(new VectorScene(world, List.of()), (g, m, a, f) -> { },
                RasterPadding.DEFAULT);
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var a = projector.plan(renderer.plan(0, 1, scale).area());
            var b = projector.plan(renderer.plan(1, 1, scale).area());
            var first = query(projector, masker, a);
            var second = query(projector, masker, b);
            var union = new MountainProjectionPlan(a.left(), Math.min(a.top(), b.top()),
                    b.right(), Math.max(a.bottom(), b.bottom()), a.margin());
            var full = query(projector, masker, union);
            compare(first, second);
            compare(first, full);
            compare(second, full);
            compare(second, query(projector, masker, b));
            compare(first, query(projector, masker, a));
        }
    }

    private static MountainContactField query(MountainProjector projector, MountainMasker masker,
                                              MountainProjectionPlan output) {
        var plan = new MountainContactPlan(output);
        var mask = masker.mask(projector.project(plan.maskPlan()));
        return masker.contacts().contact(plan, mask);
    }

    private static void compare(MountainContactField first, MountainContactField second) {
        var a = first.plan().output();
        var b = second.plan().output();
        for (int y = Math.max(a.top(), b.top()); y < Math.min(a.bottom(), b.bottom()); y++) {
            for (int x = Math.max(a.left(), b.left()); x < Math.min(a.right(), b.right()); x++) {
                assertEquals(first.toe(x, y), second.toe(x, y));
                assertEquals(first.shadow(x, y), second.shadow(x, y));
            }
        }
    }

    @Test
    void highPeakBeyondOwnerAndGlobalUpperEdge() {
        var cones = List.of(new MountainCone(584, 600, 68.6, 37.3, 0.4));
        var domain = new MountainDomain(64, 64);
        var noise = MountainNoise.world();
        var field = new MountainField(domain, cones, new MountainIndex(64, cones), noise);
        var map = new WorldMapBuilder(64).terrain(new Cell(16, 16), Terrain.MOUNTAINS)
                .terrain(new Cell(0, 0), Terrain.MOUNTAINS).build();
        var terrain = new MountainTerrain(new LandscapeGeometry(map), List.of());
        var masker = new MountainMasker(domain, noise, new MountainMaskWorld(terrain));
        var projector = new MountainProjector(field);
        int margin = projector.plan(new WorldBounds(0, 0, 1, 1)).margin();
        var whole = query(projector, masker, new MountainProjectionPlan(530, 500, 640, 650, margin));
        var crop = query(projector, masker, new MountainProjectionPlan(530, 500, 576, 576, margin));
        compare(whole, crop);
        int positive = 0;
        for (int y = 530; y < 620; y += 3) {
            var stripe = query(projector, masker, new MountainProjectionPlan(542, y, 616, y + 1, margin));
            compare(whole, stripe);
            for (int x = 542; x < 616; x++) {
                positive += stripe.shadow(x, y) > 0 ? 1 : 0;
            }
        }
        assertTrue(positive > 0);
        var edge = query(projector, masker, new MountainProjectionPlan(-12, -12, 45, 45, margin));
        assertEquals(0, edge.shadow(-4, -4));
        assertEquals(0, edge.toe(-4, -4));
    }

    @Test
    void actualRoadsPassBridgeAndSitesExcludeNonzeroKernels() {
        var terrain = new MountainTerrain(world(), roads());
        var rules = new MountainMaskWorld(terrain);
        var contacts = new MountainMasker(terrain).contacts();
        // На каждом защищённом месте принудительно подаём реальный ненулевой контакт
        // от соседнего источника, чтобы отсутствие цвета не оказалось случайным.
        for (var point : List.of(new Cell(15 * 36 + 18, 16 * 36 + 18),
                new Cell(18 * 36 + 18, 16 * 36 + 18),
                new Cell(19 * 36 + 1, 19 * 36 + 1), new Cell(20 * 36 + 35, 20 * 36 + 35),
                new Cell(21 * 36 + 18, 19 * 36 + 18), new Cell(22 * 36 + 18, 19 * 36 + 18),
                new Cell(23 * 36 + 18, 19 * 36 + 18), new Cell(24 * 36 + 18, 19 * 36 + 18))) {
            assertTrue(rules.contactExcluded(point.x(), point.y()), point.toString());
            var plan = new MountainContactPlan(new MountainProjectionPlan(point.x(), point.y(),
                    point.x() + 1, point.y() + 1, 1));
            var source = new Cell(point.x() - 2, point.y() - 1);
            var mask = synthetic(plan.maskPlan(), List.of(source));
            assertEquals(1, flatMasker().contacts().contact(plan, mask).shadow(point.x(), point.y()));
            var result = contacts.contact(plan, mask);
            assertEquals(0, result.shadow(point.x(), point.y()));
            assertEquals(0, result.toe(point.x(), point.y()));
        }
    }

    @Test
    void cancellationFrozenAndAbsoluteMemory() {
        var masker = flatMasker();
        var plan = new MountainContactPlan(new MountainProjectionPlan(100, 100, 102, 102, 1));
        var mask = synthetic(plan.maskPlan(), List.of(new Cell(100, 100)));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> masker.contacts().contact(plan, mask));
        } finally {
            Thread.interrupted();
        }
        var buffer = new MountainContactField.Buffer(plan);
        buffer.maximize(0, .5f, .7f);
        var field = buffer.publish();
        assertEquals(.5f, field.toe(100, 100));
        assertEquals(.7f, field.shadow(100, 100));
        assertThrows(IllegalStateException.class, () -> buffer.finish(0, 0, 0));
        int side = MountainFieldPlan.BLOCK_SIDE;
        var abs = new MountainContactPlan(new MountainProjectionPlan(0, 0, side, side,
                (int) Math.ceil(MountainField.MAX_HEIGHT) + 1));
        assertEquals(8L * side * side, abs.resultBytes());
        assertEquals(MountainMask.resultBytes(abs.maskPlan()) + abs.resultBytes(), abs.scratchBytes());
    }

    private static LandscapeGeometry world() {
        var map = new WorldMapBuilder(64);
        for (int y : List.of(14, 15, 17, 18)) {
            for (int x : List.of(15, 16, 17, 18)) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        for (int x = 14; x <= 17; x++) {
            map.road(new Cell(x, 16));
        }
        map.place(new MapObject(MapObject.Type.CASTLE, new Cell(19, 19)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(21, 19)))
                .place(new MapObject(MapObject.Type.LIBRARY, new Cell(22, 19)))
                .place(new MapObject(MapObject.Type.RUINS, new Cell(23, 19)));
        map.terrain(new Cell(24, 19), Terrain.RIVER).bridge(new Cell(24, 19)).road(new Cell(25, 19));
        return new LandscapeGeometry(map.build());
    }

    private static List<RoadLine> roads() {
        return List.of(new Line(new Cell(14, 16), new Cell(15, 16)),
                new Line(new Cell(15, 16), new Cell(16, 16)), new Line(new Cell(16, 16), new Cell(17, 16)),
                new Line(new Cell(24, 19), new Cell(25, 19)));
    }

    private record Line(Cell from, Cell to) implements RoadLine {
    }
}
