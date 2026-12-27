package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.VectorScene;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeadowGroupsTest {
    @Test
    void allSizesHaveBoundedDeterministicGroupsAndReusableSamples() {
        for (int size : List.of(64, 128, 256)) {
            var geometry = new LandscapeGeometry(new WorldMapBuilder(size).build());
            var first = MeadowGroups.figures(geometry);
            assertEquals(first, MeadowGroups.figures(new LandscapeGeometry(new WorldMapBuilder(size).build())));
            long groups = first.stream().filter(figure -> figure.ordinal() == 0).count();
            double density = (double) groups / (size * size);
            assertTrue(density > 0.49 && density < 0.57, () -> "Плотность групп: " + density);
            assertTrue(first.size() <= 11L * groups && first.size() > groups * 3);
            double members = (double) (first.size() - groups) / groups;
            assertTrue(members > 3.3 && members < 4.0, () -> "Членов на группу: " + members);
            assertEquals(128, MeadowGroups.sampleCount());
            assertTrue(first.stream().allMatch(figure -> figure.sample() < MeadowGroups.sampleCount()));
        }
    }

    @Test
    void groupAndMemberSpacingHoldsAcrossOwnersAndQueries() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64).build());
        var figures = MeadowGroups.figures(geometry);
        var groups = figures.stream().filter(figure -> figure.ordinal() == 0).toList();
        var members = figures.stream().filter(figure -> figure.ordinal() != 0).toList();
        var families = new HashSet<Integer>();
        groups.forEach(figure -> families.add((figure.sample() - MeadowDetails.sampleCount())
                / MeadowDetails.VARIANTS));
        assertEquals(8, families.size());
        checkSpacing(groups, 22.0 * 22);
        checkSpacing(members, 10);
        var byOwner = new HashSet<Cell>();
        for (var figure : figures) {
            if (figure.ordinal() == 0) {
                assertTrue(byOwner.add(figure.owner()));
                assertEquals(-1, figure.depth());
            } else {
                assertTrue(byOwner.contains(figure.owner()));
                assertEquals(figure.y(), figure.depth());
            }
        }
        var scene = new VectorScene(geometry, figures.reversed());
        var area = new WorldBounds(16, 16, 32, 32);
        assertEquals(scene.figures().stream().filter(figure -> figure.bounds().intersects(area)).toList(),
                scene.query(area));
    }

    private static void checkSpacing(List<VectorFigure> figures, double squaredPixels) {
        var byCell = new HashMap<Cell, List<VectorFigure>>();
        for (var figure : figures) {
            var cell = new Cell((int) Math.floor(figure.x()), (int) Math.floor(figure.y()));
            for (int y = cell.y() - 1; y <= cell.y() + 1; y++) {
                for (int x = cell.x() - 1; x <= cell.x() + 1; x++) {
                    for (var other : byCell.getOrDefault(new Cell(x, y), List.of())) {
                        double dx = (figure.x() - other.x()) * RasterScale.CELL_PIXELS;
                        double dy = (figure.y() - other.y()) * RasterScale.CELL_PIXELS;
                        assertTrue(dx * dx + dy * dy + 1e-9 >= squaredPixels);
                    }
                }
            }
            byCell.computeIfAbsent(cell, unused -> new ArrayList<>()).add(figure);
        }
    }

    @Test
    void fullBoundsAndActualAntialiasPixelsAvoidEveryForbiddenCell() {
        var geometry = mixed();
        var figures = MeadowGroups.figures(geometry);
        assertTrue(figures.stream().allMatch(figure -> MeadowPlacement.allowed(geometry, figure.bounds())));
        var scene = new VectorScene(geometry, figures);
        for (double ratio : List.of(0.25, 0.5, 0.75, 1.0, 1.2349, 1.25, 1.5, 1.75, 2.0)) {
            checkMask(scene, ratio);
        }
    }

    private static LandscapeGeometry mixed() {
        return new LandscapeGeometry(new WorldMapBuilder(64)
                .terrain(new Cell(5, 5), Terrain.HILLS)
                .terrain(new Cell(6, 5), Terrain.FOREST)
                .terrain(new Cell(7, 5), Terrain.WATER)
                .terrain(new Cell(8, 5), Terrain.RIVER).bridge(new Cell(8, 5))
                .terrain(new Cell(9, 5), Terrain.SWAMP)
                .road(new Cell(8, 4)).road(new Cell(8, 6))
                .place(new MapObject(MapObject.Type.CASTLE, new Cell(4, 7)))
                .place(new MapObject(MapObject.Type.RUINS, new Cell(12, 10)))
                .place(new MapObject(MapObject.Type.LIBRARY, new Cell(11, 7)))
                .place(new MapObject(MapObject.Type.TEMPLE, new Cell(13, 7))).build());
    }

    private static void checkMask(VectorScene scene, double ratio) {
        var scale = new RasterScale(ratio, ratio);
        int side = scale.edgeX(16);
        var image = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.scale(scale.cellWidth(), scale.cellHeight());
            MeadowGroups.draw(g, scene.query(new WorldBounds(0, 0, 16, 16)));
        } finally {
            g.dispose();
        }
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) != 0) {
                int x = (int) Math.floor((i % side + 0.5) / scale.cellWidth());
                int y = (int) Math.floor((i / side + 0.5) / scale.cellHeight());
                assertTrue(scene.geometry().meadowCell(x, y), "Pixel on forbidden cell: " + x + "," + y);
                count++;
            }
        }
        assertTrue(count > 0);
    }
}
