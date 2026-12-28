package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.RoadSegment;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.verifyBases;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.verifySpacing;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.distance;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.verifyFootprint;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.blocks;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.primaryAt;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.fixture;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.digest;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.oracleMap;
import static com.kniazkov.war.ui.map.vector.forest.ForestPlacementFixture.roadMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка реальной географии, полного охвата и независимого перебора оснований. */
class ForestPlacementTest {
    @Test
    void independentBruteForceJavaScriptMatchesAllStableWorldCoordinates() throws Exception {
        var map = oracleMap();
        var geometry = new LandscapeGeometry(map);
        var figures = ForestPlanting.figures(geometry, List.of());
        assertEquals(fixture(), digest(figures));
        assertEquals(figures, ForestPlanting.figures(new LandscapeGeometry(oracleMap()), List.of()));
        verifyBases(map, figures);
        verifySpacing(figures);
        assertEquals(9, primaryAt(figures, new Cell(2, 2)));
        assertEquals(7, primaryAt(figures, new Cell(8, 8)));
        assertEquals(9, primaryAt(figures, new Cell(14, 14)));
        assertEquals(9, primaryAt(figures, new Cell(15, 15)));
        assertTrue(primaryAt(figures, new Cell(0, 22)) > 0);
        assertTrue(figures.stream().anyMatch(figure -> !ForestFootprint.sapling(figure) && figure.sample() >= 12));
        assertTrue(figures.stream().anyMatch(figure -> !ForestFootprint.sapling(figure) && figure.sample() < 12));
        long saplings = figures.stream().filter(ForestFootprint::sapling).count();
        assertTrue(saplings > 0.30 * (figures.size() - saplings) && saplings < .42 * (figures.size() - saplings));
    }

    @Test
    void realRoadBridgeCastleAliasesAndNarrowPassKeepBasesClear() {
        var map = roadMap();
        var geometry = new LandscapeGeometry(map);
        var roads = RoadSegment.on(map);
        var figures = ForestPlanting.figures(geometry, roads);
        verifyBases(map, figures);
        verifySpacing(figures);
        for (var figure : figures) {
            double distance = distance(figure, roads);
            assertTrue(distance >= 9.2 - 1e-9, () -> "Посадка на дороге " + figure);
        }
        assertTrue(figures.stream().anyMatch(figure -> !ForestFootprint.sapling(figure)
                && geometry.hasRoad(figure.owner())));
        assertTrue(figures.stream().anyMatch(ForestFootprint::foreground));
        assertTrue(figures.stream().noneMatch(figure -> figure.owner().equals(new Cell(21, 16))));
        assertTrue(figures.stream().noneMatch(figure -> map.objectAt(figure.owner()).isPresent()));
        var permuted = new ArrayList<>(roads);
        permuted.addAll(roads.stream().map(road -> new RoadSegment(road.to(), road.from())).toList());
        Collections.reverse(permuted);
        assertEquals(figures, ForestPlanting.figures(geometry, permuted));
        assertTrue(ForestPlanting.figures(geometry, List.of()).stream().noneMatch(ForestFootprint::foreground));
    }

    @Test
    void completeCrownAndShadowFootprintsStayIndexedInGlobalDepthOrder() {
        var map = roadMap();
        var geometry = new LandscapeGeometry(map);
        var figures = ForestPlanting.figures(geometry, RoadSegment.on(map));
        var scene = new VectorScene(geometry, figures);
        assertEquals(figures, scene.figures());
        assertEquals(figures, figures.stream().sorted(VectorFigure.ORDER).toList());
        var four = blocks(scene, false);
        assertEquals(four, blocks(scene, true));
        assertEquals(scene.query(new WorldBounds(0, 0, 32, 32)), four);
        var identities = new HashSet<String>();
        boolean overhang = false;
        for (var figure : figures) {
            assertEquals(figure.y(), figure.depth());
            assertTrue(identities.add(figure.owner() + ":" + figure.ordinal()));
            assertEquals(ForestFootprint.bounds(figure), figure.bounds());
            verifyFootprint(figure);
            overhang |= figure.bounds().top() < figure.owner().y();
        }
        assertTrue(overhang, "Кроны за пределами клетки не должны теряться");
    }

    @Test
    void originalShadowEllipsesUseFinalScaleAndRoundedLogicalCoordinates() {
        var candidate = ForestCandidate.at(90.1, 75.2, 1.23, 12);
        var owner = candidate.owner();
        var main = candidate.figure(owner, ForestFootprint.ordinal(0, true));
        var shadows = ForestFootprint.shadows(main);
        assertEquals(List.of(new ForestShadow(938 / 360.0, 727 / 360.0, 160 / 360.0, 111 / 360.0),
                new ForestShadow(921 / 360.0, 752 / 360.0, 86 / 360.0, 37 / 360.0),
                new ForestShadow(931 / 360.0, 604 / 360.0, 123 / 360.0, 123 / 360.0)), shadows);
        assertTrue(ForestFootprint.shadows(candidate.figure(owner, main.ordinal() | 1)).isEmpty());
    }

    @Test
    void broadForestWithClearingHasBoundedDensityAndIndependentCancellation() {
        var builder = new WorldMapBuilder(64);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                if (x < 11 || x > 20 || y < 11 || y > 20) {
                    builder.terrain(new Cell(x, y), Terrain.FOREST);
                }
            }
        }
        var map = builder.build();
        var geometry = new LandscapeGeometry(map);
        var figures = ForestPlanting.figures(geometry, List.of());
        var scene = new VectorScene(geometry, figures);
        long count = figures.stream().filter(figure -> !ForestFootprint.sapling(figure)).count();
        assertTrue(count > 5 * 924 && count < 16 * 924, "Плотность " + count / 924.0);
        assertTrue(scene.query(new WorldBounds(13, 13, 19, 19)).isEmpty());
        assertTrue(scene.indexedReferences() < 4L * figures.size());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class, () -> ForestPlanting.figures(geometry, List.of()));
        } finally {
            Thread.interrupted();
        }
    }

}
