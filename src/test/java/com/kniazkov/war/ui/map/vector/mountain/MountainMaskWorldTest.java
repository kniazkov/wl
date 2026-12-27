package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterCache;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.RoadLine;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainMaskWorldTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void actualNarrowPassWithNoRoadKeepsBothEndsAndDoesNotCutMountainCells() {
        var terrain = terrain(false);
        var rules = new MountainMaskWorld(terrain);
        var mask = mask(terrain, new WorldBounds(12, 12, 20, 20));
        int y = 16 * 36 + 18;
        for (int x = 14 * 36 + 18; x <= 18 * 36 + 18; x++) {
            assertTrue(rules.protectedPoint(x, y), "Реальная связная горловина x=" + x);
            assertEquals(-50, mask.base(x, y));
            assertEquals(0, mask.tone(x, y));
        }
        for (int row : List.of(14, 15, 17, 18)) {
            for (int column : List.of(15, 16, 17)) {
                assertFalse(rules.protectedPoint(column * 36 + 18, row * 36 + 18));
            }
        }
        // На реальных горных гребнях остаётся непрерывная видимая порода.
        int visible = 0;
        for (int yy = 13 * 36; yy < 16 * 36; yy++) {
            for (int x = 15 * 36; x < 18 * 36; x++) {
                visible += mask.base(x, yy) > 1 ? 1 : 0;
            }
        }
        assertTrue(visible > 3000);
    }

    @Test
    void actualDiagonalAndVerticalRoadUseBothDistancesNotHorizontalAssumption() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64)
                .road(new Cell(10, 10)).road(new Cell(11, 11)).road(new Cell(11, 12)).build());
        var rules = new MountainMaskWorld(new MountainTerrain(geometry, List.of(
                new Line(new Cell(11, 11), new Cell(11, 12)), new Line(new Cell(10, 10), new Cell(11, 11)))));
        // На середине диагонали и вертикали удаление до реального отрезка равно нулю.
        assertEquals(-8, rules.clearance(396, 396, 0).distance(), 1e-12);
        assertEquals(-8, rules.clearance(414, 432, 0).distance(), 1e-12);
        assertEquals(Math.sqrt(200) - 8, rules.clearance(406, 386, 0).distance(), 1e-12);
        // Передний склон может закрыть экранную ось дороги, если источник находится за её краем.
        var near = rules.clearance(396, 396, 32);
        assertTrue(near.near());
        assertEquals(10, near.distance(), 1e-12);
        var far = rules.clearance(396, 386, 0);
        assertFalse(far.near());
        assertEquals(Math.sqrt(50) - 8, far.distance(), 1e-12);
        assertTrue(Double.isInfinite(rules.clearance(36, 36, 0).distance()));
        assertFalse(rules.protectedPoint(396, 396));
    }

    @Test
    void castleAliasesAndOtherSitesAndBridgeCannotBeObscured() {
        var builder = new WorldMapBuilder(64);
        for (int y = 5; y < 11; y++) {
            for (int x = 5; x < 14; x++) {
                builder.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        place(builder, MapObject.Type.CASTLE, 6, 7);
        place(builder, MapObject.Type.TEMPLE, 9, 7);
        place(builder, MapObject.Type.LIBRARY, 10, 7);
        place(builder, MapObject.Type.RUINS, 11, 7);
        var bridge = new Cell(12, 7);
        builder.terrain(bridge, Terrain.RIVER).bridge(bridge)
                .terrain(new Cell(13, 7), Terrain.PLAIN).road(new Cell(13, 7));
        var geometry = new LandscapeGeometry(builder.build());
        var terrain = new MountainTerrain(geometry, List.of(new Line(bridge, new Cell(13, 7))));
        var rules = new MountainMaskWorld(terrain);
        var mask = mask(terrain, new WorldBounds(4, 4, 15, 12));
        for (int y = 7 * 36; y < 9 * 36; y++) {
            for (int x = 6 * 36; x < 8 * 36; x++) {
                assertTrue(rules.protectedPoint(x, y));
                assertEquals(-50, mask.base(x, y));
                assertEquals(0, mask.tone(x, y));
            }
        }
        for (int column : List.of(9, 10, 11, 12)) {
            int x = column * 36 + 18;
            int y = 7 * 36 + 18;
            assertTrue(rules.protectedPoint(x, y));
            assertEquals(-50, mask.base(x, y));
            assertEquals(0, mask.tone(x, y));
        }
        assertFalse(rules.protectedPoint(5 * 36 + 18, 7 * 36 + 18));
    }

    @Test
    void diagonalPassAndRealRoadRemainConnectedButNotAcrossUnbridgedWaterOrMountain() {
        var map = new WorldMapBuilder(64);
        for (var cell : List.of(new Cell(10, 9), new Cell(9, 10), new Cell(11, 10), new Cell(10, 11),
                new Cell(12, 11), new Cell(11, 12), new Cell(10, 0))) {
            map.terrain(cell, Terrain.MOUNTAINS);
        }
        var a = new Cell(9, 9);
        var b = new Cell(10, 10);
        var c = new Cell(11, 11);
        map.road(a).road(b).road(c).terrain(new Cell(12, 12), Terrain.RIVER);
        var terrain = new MountainTerrain(new LandscapeGeometry(map.build()),
                List.of(new Line(a, b), new Line(b, c)));
        var rules = new MountainMaskWorld(terrain);
        var mask = mask(terrain, new WorldBounds(8, 8, 14, 14));
        for (int xy = 9 * 36 + 18; xy <= 11 * 36 + 18; xy++) {
            assertTrue(rules.protectedPoint(xy, xy));
            assertEquals(-50, mask.base(xy, xy));
            assertEquals(0, mask.tone(xy, xy));
        }
        assertFalse(rules.protectedPoint(12 * 36 + 18, 12 * 36 + 18));
        assertFalse(rules.protectedPoint(10 * 36 + 18, 9 * 36 + 18));
        var edge = mask(terrain, new WorldBounds(8, -1, 13, 2));
        assertEquals(-50, edge.base(10 * 36 + 18, -4));
        assertEquals(0, edge.tone(10 * 36 + 18, -4));
    }

    private static void place(WorldMapBuilder builder, MapObject.Type type, int x, int y) {
        for (int dy = 0; dy < type.size(); dy++) {
            for (int dx = 0; dx < type.size(); dx++) {
                builder.terrain(new Cell(x + dx, y + dy), Terrain.PLAIN);
            }
        }
        builder.place(new MapObject(type, new Cell(x, y)));
    }

    @Test
    void twoRidgesAndPassAcrossRealSeamsMatchUnionAndReverseAtNineScales() {
        var terrain = terrain(true);
        var projector = new MountainProjector(new MountainField(terrain));
        var masker = new MountainMasker(terrain);
        var renderer = new BlockRasterizer(new VectorScene(terrain.geometry(), List.of()),
                (g, m, a, f) -> { }, RasterPadding.DEFAULT);
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var a = projector.plan(renderer.plan(0, 1, scale).area());
            var b = projector.plan(renderer.plan(1, 1, scale).area());
            var left = masker.mask(projector.project(a));
            var right = masker.mask(projector.project(b));
            var union = new MountainProjectionPlan(a.left(), Math.min(a.top(), b.top()),
                    b.right(), Math.max(a.bottom(), b.bottom()), a.margin());
            var full = masker.mask(projector.project(union));
            compare(left, right);
            compare(left, full);
            compare(right, full);
            compare(right, masker.mask(projector.project(b)));
            compare(left, masker.mask(projector.project(a)));
        }
    }

    private static void compare(MountainMask first, MountainMask second) {
        var a = first.plan();
        var b = second.plan();
        for (int y = Math.max(a.top(), b.top()); y < Math.min(a.bottom(), b.bottom()); y++) {
            for (int x = Math.max(a.left(), b.left()); x < Math.min(a.right(), b.right()); x++) {
                assertEquals(first.base(x, y), second.base(x, y));
                assertEquals(first.tone(x, y), second.tone(x, y));
            }
        }
    }

    @Test
    void edgesAndCancellationAndFrozenBuffers() {
        var terrain = terrain(false);
        var projector = new MountainProjector(new MountainField(terrain));
        var masker = new MountainMasker(terrain);
        var projection = projector.project(projector.plan(new WorldBounds(-1, -1, 2, 2)));
        var mask = masker.mask(projection);
        assertEquals(-50, mask.base(-4, -4));
        assertEquals(0, mask.tone(-4, -4));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> masker.mask(projection));
            assertThrows(CancellationException.class, () -> new MountainMasker(terrain));
        } finally {
            Thread.interrupted();
        }
        var buffer = new MountainMask.Buffer(projection.plan());
        buffer.write(0, 3, .5f);
        var frozen = buffer.publish();
        assertEquals(3, frozen.base(projection.plan().left(), projection.plan().top()));
        assertThrows(IllegalStateException.class, () -> buffer.write(0, 5, 1));
        assertThrows(IllegalStateException.class, buffer::publish);
    }

    @Test
    void maxMaskPhaseHasNoRetainedSourceOrAdditionalBuffers() {
        int side = MountainProjectionPlan.MAX_SIDE;
        var plan = new MountainProjectionPlan(0, 0, side, side, (int) Math.ceil(MountainField.MAX_HEIGHT) + 1);
        assertEquals(8L * side * side, MountainMask.resultBytes(plan));
        assertEquals(plan.resultBytes() + MountainMask.resultBytes(plan), MountainMasker.scratchBytes(plan));
        assertTrue(MountainMasker.scratchBytes(plan) < RasterCache.DEFAULT_BUDGET);
        assertEquals(4096, new MountainMaskWorld(terrain(false)).payloadBytes());
    }

    private static MountainMask mask(MountainTerrain terrain, WorldBounds bounds) {
        var projector = new MountainProjector(new MountainField(terrain));
        return new MountainMasker(terrain).mask(projector.project(projector.plan(bounds)));
    }

    private static MountainTerrain terrain(boolean road) {
        var map = new WorldMapBuilder(64);
        for (int y : List.of(14, 15, 17, 18)) {
            for (int x : List.of(15, 16, 17)) {
                map.terrain(new Cell(x, y), Terrain.MOUNTAINS);
            }
        }
        var roads = new ArrayList<RoadLine>();
        if (road) {
            for (int x = 14; x <= 18; x++) {
                map.road(new Cell(x, 16));
                if (x > 14) {
                    roads.add(new Line(new Cell(x - 1, 16), new Cell(x, 16)));
                }
            }
        }
        return new MountainTerrain(new LandscapeGeometry(map.build()), roads);
    }

    private record Line(Cell from, Cell to) implements RoadLine {
    }
}
