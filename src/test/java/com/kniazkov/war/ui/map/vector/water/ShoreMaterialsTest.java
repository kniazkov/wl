package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Глобальная сетка материалов не зависит от блока, запроса или очередности. */
class ShoreMaterialsTest {
    @Test
    void actualAllMapSizesHaveExactSplitReverseAndExteriorCrop() {
        for (int size : List.of(64, 128, 256)) {
            var line = new Shoreline(ShoreBaseTest.topology(size));
            int seam = size / 2 * 36;
            var whole = new ShorePlan(seam - 42, seam - 43, seam + 41, seam + 40);
            var reference = line.materials(whole);
            var cuts = List.of(new ShorePlan(whole.left(), whole.top(), seam + 3, seam - 5),
                    new ShorePlan(seam + 3, whole.top(), whole.right(), seam - 5),
                    new ShorePlan(whole.left(), seam - 5, seam + 3, whole.bottom()),
                    new ShorePlan(seam + 3, seam - 5, whole.right(), whole.bottom()));
            for (var cut : cuts.reversed()) {
                compare(reference, line.materials(cut));
            }
            for (var cut : cuts) {
                compare(reference, line.materials(cut));
            }
            var edge = line.materials(new ShorePlan(-12, -11, 41, 42));
            compare(edge, line.materials(new ShorePlan(-12, -11, -5, 42)));
            compare(edge, line.materials(new ShorePlan(-5, -11, 41, 42)));
            for (var material : ShoreMaterial.values()) {
                assertEquals(edge.value(material, -3, -3), edge.value(material, -12, -11));
            }
        }
    }

    @Test
    void dryAndRiverOnlyMapsNeverProduceWaterOrSandButAllSeaHasDepth() {
        for (Terrain type : List.of(Terrain.PLAIN, Terrain.HILLS, Terrain.MOUNTAINS, Terrain.FOREST, Terrain.RIVER)) {
            var line = new Shoreline(new ShoreSource(2, 2, (x, y) -> type), 84615);
            var materials = line.materials(new ShorePlan(-3, -3, 74, 74));
            for (var material : ShoreMaterial.values()) {
                assertEquals(0f, materials.value(material, 18, 18));
                assertEquals(0f, materials.value(material, -3, -3));
            }
        }
        var sea = new Shoreline(new ShoreSource(2, 2, (x, y) -> Terrain.WATER), 84615);
        var materials = sea.materials(new ShorePlan(0, 0, 73, 73));
        assertTrue(materials.value(ShoreMaterial.DEPTH, 36, 36) > 100);
        assertEquals(0f, materials.value(ShoreMaterial.SHADE, 36, 36));
        assertEquals(0f, materials.value(ShoreMaterial.SURF, 36, 36));
    }

    @Test
    void fourLandTypesRetainDistinctCoastalWeightsAndBoundedMaterialRanges() {
        for (Terrain type : List.of(Terrain.PLAIN, Terrain.HILLS, Terrain.MOUNTAINS, Terrain.FOREST)) {
            var source = new ShoreSource(4, 4, (x, y) -> x < 2 ? type : Terrain.WATER);
            var materials = new Shoreline(source, 84615).materials(new ShorePlan(36, 36, 109, 109));
            var strengths = new double[ShoreMaterial.values().length];
            for (int y = 36; y <= 108; y++) {
                for (int x = 36; x <= 108; x++) {
                    for (var material : ShoreMaterial.values()) {
                        float value = materials.value(material, x, y);
                        assertTrue(Float.isFinite(value) && value >= 0);
                        if (material != ShoreMaterial.DEPTH) {
                            assertTrue(value <= (material == ShoreMaterial.BANK ? 1.4f : 1f));
                        }
                        strengths[material.ordinal()] += value;
                    }
                }
            }
            checkLandType(type, strengths);
        }
    }

    private static void checkLandType(Terrain type, double[] strengths) {
        double sand = strengths[ShoreMaterial.SAND.ordinal()];
        double cliff = strengths[ShoreMaterial.CLIFF.ordinal()];
        double fringe = strengths[ShoreMaterial.FRINGE.ordinal()];
        switch (type) {
            case PLAIN -> assertTrue(sand > cliff && sand > fringe);
            case HILLS -> assertTrue(cliff > fringe);
            case MOUNTAINS -> assertTrue(cliff > sand && cliff > fringe);
            case FOREST -> assertTrue(fringe > sand && fringe > cliff);
            default -> throw new AssertionError(type);
        }
    }

    @Test
    void actualMouthUsesRepairedDoubleForWetMaterialsButRiverCentreRemainsDry() {
        var water = new Cell(4, 4);
        var river = new Cell(5, 4);
        var map = new WorldMapBuilder(64).terrain(water, Terrain.WATER)
                .terrain(river, Terrain.RIVER).bridge(river).build();
        var topology = new WaterTopology(new LandscapeGeometry(map));
        var line = new Shoreline(topology);
        var materials = line.materials(new ShorePlan(140, 140, 218, 185));
        var base = materials.shore().base();
        int repaired = 0;
        for (int y = 158; y <= 166; y++) {
            for (int x = 180; x <= 186; x++) {
                assertTrue(materials.shore().distance(x, y) >= 1);
                assertTrue(materials.value(ShoreMaterial.DEPTH, x, y) >= .01f);
                if (line.original(base, x, y) < 0) {
                    assertEquals(0f, materials.value(ShoreMaterial.DEPTH, x, y, line.original(base, x, y)));
                    repaired++;
                }
            }
        }
        assertTrue(repaired > 0);
        assertEquals(0f, materials.value(ShoreMaterial.DEPTH, 198, 162));
        assertEquals(Terrain.RIVER, map.terrain(river));
        assertTrue(map.hasBridge(river));
    }

    @Test
    void directReadOutsideRegionFailsAndCancelledPreparationCannotPublish() {
        var line = new Shoreline(new ShoreSource(4, 4, (x, y) -> Terrain.WATER), 13);
        var plan = new ShorePlan(0, 0, 37, 37);
        var materials = line.materials(plan);
        assertThrows(IndexOutOfBoundsException.class, () -> materials.value(ShoreMaterial.DEPTH, 37, 0));
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> line.materials(plan));
        } finally {
            Thread.interrupted();
        }
    }

    private static void compare(ShoreMaterials reference, ShoreMaterials actual) {
        var plan = actual.shore().plan();
        for (int y = plan.top(); y < plan.bottom(); y++) {
            for (int x = plan.left(); x < plan.right(); x++) {
                for (var material : ShoreMaterial.values()) {
                    assertEquals(Float.floatToRawIntBits(reference.value(material, x, y)),
                            Float.floatToRawIntBits(actual.value(material, x, y)));
                }
            }
        }
    }
}
