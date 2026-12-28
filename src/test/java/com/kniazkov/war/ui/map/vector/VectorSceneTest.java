package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Глубина, устойчивые идентичности и выборка полных контуров вместо точек установки. */
final class VectorSceneTest {
    @Test
    void overhangFromOutsideQueryAppearsOnceAndRenderingOrderIsGlobal() {
        var geometry = new LandscapeGeometry(SceneFixtures.builder(64).build());
        var tree = figure(FigureLayer.FOREST, new Cell(15, 16), 0, 17, new WorldBounds(14, 14, 17, 18));
        var second = figure(FigureLayer.FOREST, new Cell(16, 15), 0, 16, new WorldBounds(15, 14, 18, 17));
        var shadow = figure(FigureLayer.GROUND, new Cell(18, 17), 0, 20, new WorldBounds(14, 14, 20, 20));
        var border = figure(FigureLayer.ROAD, new Cell(15, 15), 0, 15, new WorldBounds(15, 15, 16, 16));
        var source = new ArrayList<>(List.of(tree, shadow, border, second));
        var scene = new VectorScene(geometry, source);
        source.clear();
        assertSame(geometry, scene.geometry());
        assertEquals(List.of(shadow, border, second, tree), scene.figures());
        var adjacent = new WorldBounds(16, 16, 17, 17);
        assertEquals(List.of(shadow, second, tree), scene.query(adjacent));
        assertTrue(scene.contains(adjacent, FigureLayer.FOREST));
        assertTrue(scene.contains(adjacent, FigureLayer.GROUND));
        assertFalse(scene.contains(adjacent, FigureLayer.ROAD));
        assertEquals(List.of(shadow, border, second, tree), scene.query(new WorldBounds(15, 15, 17, 17)));
        assertEquals(List.of(shadow, border, second, tree),
                new VectorScene(geometry, scene.figures().reversed()).query(new WorldBounds(15, 15, 17, 17)));
        assertEquals(13, scene.indexedReferences());
        assertThrows(UnsupportedOperationException.class, () -> scene.figures().clear());
        assertThrows(UnsupportedOperationException.class, () -> scene.query(adjacent).clear());
    }

    @Test
    void largeAndOutsideBoundsRemainExactWithoutLargeAllocationAndEmptyQueriesWork() {
        var geometry = new LandscapeGeometry(SceneFixtures.builder(64).build());
        var huge = figure(FigureLayer.WATER, new Cell(1, 1), 0, 1,
                new WorldBounds(-Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE));
        var edge = figure(FigureLayer.FOREST, new Cell(0, 0), 0, 1, new WorldBounds(-1, -1, 1, 1));
        var tiny = figure(FigureLayer.MEADOW, new Cell(0, 0), 0, 1,
                new WorldBounds(0, 0, Double.MIN_VALUE, Double.MIN_VALUE));
        var scene = new VectorScene(geometry, List.of(edge, huge, tiny));
        assertEquals(3, scene.indexedReferences());
        assertEquals(List.of(huge, edge), scene.query(new WorldBounds(-0.9, -0.9, -0.1, -0.1)));
        assertEquals(List.of(tiny, huge, edge), scene.query(new WorldBounds(0, 0, 1, 1)));
        assertEquals(List.of(huge), scene.query(new WorldBounds(0, 63, 64, 64)));
        assertTrue(scene.query(new WorldBounds(0, 0, 0, 1)).isEmpty());
        assertTrue(scene.contains(new WorldBounds(-0.9, -0.9, -0.1, -0.1), FigureLayer.FOREST));
        assertFalse(scene.contains(new WorldBounds(0, 0, 0, 1), FigureLayer.WATER));
        assertFalse(scene.contains(new WorldBounds(1, 1, 2, 2), FigureLayer.FOREST));
        assertTrue(new VectorScene(geometry, List.of()).query(new WorldBounds(0, 0, 64, 64)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new WorldBounds(1, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new WorldBounds(Double.NaN, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new WorldBounds(0, 0, Double.POSITIVE_INFINITY, 1));
    }

    @Test
    void rejectsRepeatedIdentityOrInvalidFigureEvenWhenParametersDiffer() {
        var geometry = new LandscapeGeometry(SceneFixtures.builder(64).build());
        var bounds = new WorldBounds(15, 15, 17, 17);
        var one = figure(FigureLayer.FOREST, new Cell(15, 15), 0, 1, bounds);
        var duplicate = figure(FigureLayer.FOREST, new Cell(15, 15), 0, 2, bounds);
        assertThrows(IllegalArgumentException.class, () -> new VectorScene(geometry, List.of(one, duplicate)));
        var outside = figure(FigureLayer.FOREST, new Cell(64, 15), 0, 1, bounds);
        assertThrows(IllegalArgumentException.class, () -> new VectorScene(geometry, List.of(outside)));
        assertThrows(IllegalArgumentException.class,
                () -> figure(FigureLayer.FOREST, new Cell(15, 15), 0, Double.NaN, bounds));
        assertThrows(IllegalArgumentException.class,
                () -> figure(FigureLayer.FOREST, new Cell(15, 15), 0, 1, new WorldBounds(1, 1, 1, 1)));
    }

    @Test
    void allMapSizesStoreOnlyCompactRecordsAndQueriesMatchFullScan() {
        for (int size : List.of(64, 128, 256)) {
            var geometry = new LandscapeGeometry(SceneFixtures.builder(size).build());
            var records = new ArrayList<VectorFigure>();
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    var cell = new Cell(x, y);
                    int sample = Math.floorMod(geometry.variation(cell, FigureLayer.MEADOW, 0, 0), 12);
                    records.add(new VectorFigure(FigureLayer.MEADOW, cell, 0, sample, x + 0.5, y + 0.5,
                            y + 0.5, 1, 0, new WorldBounds(x - 0.25, y - 0.5, x + 1.25, y + 1)));
                }
            }
            var scene = new VectorScene(geometry, records.reversed());
            assertEquals(size * size, scene.figures().size());
            assertTrue(scene.indexedReferences() <= 4L * size * size);
            for (int y : List.of(0, 16, size - 16)) {
                for (int x : List.of(0, 16, size - 16)) {
                    var area = new WorldBounds(x, y, x + 16, y + 16);
                    var expected = records.stream().filter(item -> item.bounds().intersects(area)).toList();
                    assertEquals(expected, scene.query(area));
                    assertEquals(!expected.isEmpty(), scene.contains(area, FigureLayer.MEADOW));
                    assertFalse(scene.contains(area, FigureLayer.FOREST));
                }
            }
        }
    }

    private static VectorFigure figure(FigureLayer layer, Cell owner, int ordinal, double depth,
                                       WorldBounds bounds) {
        return new VectorFigure(layer, owner, ordinal, 0, owner.x() + 0.5, owner.y() + 0.5,
                depth, 1, 0, bounds);
    }
}
