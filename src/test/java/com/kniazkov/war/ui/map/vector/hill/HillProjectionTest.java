package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterPadding;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HillProjectionTest {
    private static final List<Double> SCALES = List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0);

    @Test
    void exactOriginalAndAdaptedNumericProjection() throws NoSuchAlgorithmException {
        for (var fixture : ProjectionOracleFixtures.cases()) {
            var field = fixture.field();
            var projector = new HillProjector(field);
            var plan = new HillProjectionPlan(-2, -2, field.width() * 36 + 3, field.height() * 36 + 3,
                    (int) Math.ceil(field.maxHeight()) + 2);
            var result = projector.project(plan);
            var digests = new Digests(fixture.name());
            int gapCount = 0;
            for (int y = plan.top(); y < plan.bottom(); y++) {
                for (int x = plan.left(); x < plan.right(); x++) {
                    double source = result.sourceY(x, y);
                    float shade = result.shade(x, y);
                    assertTrue(source >= y - 1e-10 && result.depth(x, y) <= field.maxHeight() + 1e-10);
                    assertTrue(shade >= -0.8000001 && shade <= 0.7800001);
                    digests.add(shade, source);
                    if (y + 1 < plan.bottom() && result.sourceY(x, y + 1) - source > 2) {
                        gapCount++;
                    }
                }
            }
            assertEquals(fixture.size(), plan.width() * plan.height());
            assertEquals(fixture.shadeDigest(), digests.shade(), fixture.name());
            assertEquals(fixture.sourceDigest(), digests.source(), fixture.name());
            assertEquals(fixture.gaps(), gapCount, fixture.name());
        }
    }

    @Test
    void allScalesAndReverseRequestOrderMatchOneIndependentLattice() {
        var map = new WorldMapBuilder(64);
        for (int y = 13; y < 20; y++) {
            for (int x = 12; x < 21; x++) {
                map.terrain(new Cell(x, y), Terrain.HILLS);
            }
        }
        var geometry = new LandscapeGeometry(map.build());
        var projector = new HillProjector(new HillField(geometry));
        var renderer = new BlockRasterizer(new VectorScene(geometry, List.of()), (g, m, a, f) -> { },
                RasterPadding.DEFAULT);
        for (double ratio : SCALES) {
            var scale = new RasterScale(ratio, ratio);
            var first = projector.plan(renderer.plan(0, 0, scale).area());
            var last = projector.plan(renderer.plan(1, 1, scale).area());
            var full = projector.project(new HillProjectionPlan(first.left(), first.top(), last.right(),
                    last.bottom(), first.verticalMargin()));
            // Канонический и обратный обход дают те же узлы, включая перекрытие обоих ореолов.
            for (int i = 3; i >= 0; i--) {
                var plan = projector.plan(renderer.plan(i % 2, i / 2, scale).area());
                compare(full, projector.project(plan));
            }
        }
    }

    private static void compare(HillProjection full, HillProjection part) {
        var plan = part.plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                assertEquals(Float.floatToRawIntBits(full.shade(x, y)), Float.floatToRawIntBits(part.shade(x, y)));
                assertEquals(full.sourceY(x, y), part.sourceY(x, y));
            }
        }
    }

    @Test
    void worstActualPaddingFitsBoundAndAccountsAllProjectionArrays() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).terrain(new Cell(16, 16), Terrain.HILLS).build());
        var projector = new HillProjector(new HillField(geometry));
        var renderer = new BlockRasterizer(new VectorScene(geometry, List.of()), (g, m, a, f) -> { },
                new RasterPadding(RasterPadding.MAX_CELLS, RasterPadding.MAX_PIXELS));
        for (double ratio : SCALES) {
            checkBudget(projector.plan(renderer.plan(1, 1, new RasterScale(ratio, ratio)).area()));
        }
        checkBudget(projector.plan(renderer.plan(1, 1, new RasterScale(0.25, 2)).area()));
        assertTrue(HillProjectionPlan.MAX_SIDE < 64 * 36);
        assertThrows(IllegalArgumentException.class,
                () -> new HillProjectionPlan(0, 0, HillProjectionPlan.MAX_SIDE + 1, 10, 2));
        assertThrows(IllegalArgumentException.class,
                () -> projector.project(new HillProjectionPlan(0, 0, 10, 10, 2)));
    }

    private static void checkBudget(HillProjectionPlan plan) {
        assertTrue(plan.width() <= HillProjectionPlan.MAX_SIDE && plan.height() <= HillProjectionPlan.MAX_SIDE);
        long output = (long) plan.width() * plan.height() * (Float.BYTES + Double.BYTES);
        assertEquals(output, plan.resultBytes());
        assertEquals(output + 3L * Float.BYTES * (plan.height() + plan.verticalMargin() + 5), plan.pixelBytes());
    }

    @Test
    void flatHasNoLightsOrOcclusionAndCancellationIsCooperative() {
        var projector = new HillProjector(new HillField(new HillMask(4, 4, (x, y) -> false)));
        var plan = projector.plan(new WorldBounds(-1, -1, 3, 3));
        var result = projector.project(plan);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                assertEquals(0, result.shade(x, y));
                assertEquals(y, result.sourceY(x, y));
                assertEquals(0, result.depth(x, y));
            }
        }
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> projector.project(plan));
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void publishedBufferCannotBeModifiedOrPublishedAgain() {
        var plan = new HillProjectionPlan(0, 0, 1, 1, 2);
        var buffer = new HillProjectionBuffer(1);
        buffer.write(0, 0.4f, 0.3);
        var result = buffer.publish(plan);
        assertThrows(IllegalStateException.class, () -> buffer.write(0, 0, 0));
        assertThrows(IllegalStateException.class, () -> buffer.shade(0, 0));
        assertThrows(IllegalStateException.class, () -> buffer.publish(plan));
        assertEquals(0.4f, result.shade(0, 0));
        assertEquals(0.3, result.sourceY(0, 0));
    }

    private static final class Digests {
        private final MessageDigest shade = MessageDigest.getInstance("SHA-256");
        private final MessageDigest source = MessageDigest.getInstance("SHA-256");
        private final ByteBuffer sf = ByteBuffer.allocate(Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        private final ByteBuffer sy = ByteBuffer.allocate(Long.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        private final String name;
        private final java.util.Map<Integer, Double> guards;
        private int index;

        Digests(String name) throws NoSuchAlgorithmException {
            this.name = name;
            guards = ProjectionOracleFixtures.guards(name);
        }

        void add(float light, double visible) {
            sf.putFloat(0, light);
            shade.update(sf.array());
            var expected = guards.get(index++);
            if (expected != null) {
                assertEquals(expected, visible, 1e-10, name);
                visible = expected;
            }
            sy.putLong(0, Math.round(visible * 1e8));
            source.update(sy.array());
        }

        String shade() {
            return HexFormat.of().formatHex(shade.digest());
        }

        String source() {
            return HexFormat.of().formatHex(source.digest());
        }
    }
}
