package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверка настоящей фазы грунта перед передними склонами и кронами. */
final class RiverSceneRootsTest {
    @Test
    void actualSurfaceRejectsWetRootsButRetainsDryTreeWithOverhangingCrown() {
        var river = new Cell(3, 3);
        var forest = new Cell(3, 4);
        var map = new WorldMapBuilder(64).terrain(river, Terrain.RIVER)
                .terrain(new Cell(4, 3), Terrain.RIVER).terrain(forest, Terrain.FOREST).build();
        var prepared = MountainSceneTest.prepare(map);
        var area = new WorldBounds(2, 2, 6, 6);
        var figures = new ArrayList<>(prepared.scene().query(area));
        var wetTree = sample(FigureLayer.FOREST, river);
        var wetGrass = sample(FigureLayer.MEADOW, river);
        var dryTree = sample(FigureLayer.FOREST, forest);
        figures.add(wetTree);
        figures.add(wetGrass);
        figures.add(dryTree);
        var image = new BufferedImage(216, 216, BufferedImage.TYPE_INT_ARGB_PRE);
        var pen = image.createGraphics();
        try {
            pen.scale(36, 36);
            var actual = (ClassicScene) prepared.painter();
            var rooted = actual.drawSurface(pen, prepared.scene().geometry(), area, figures);
            assertFalse(rooted.contains(wetTree));
            assertFalse(rooted.contains(wetGrass));
            // Одну и ту же крону разрешено рисовать над соседней водой:
            // проверяется основание, а не полный прямоугольник рисунка.
            assertTrue(rooted.contains(dryTree));
            assertTrue(dryTree.bounds().intersects(new WorldBounds(3, 3, 4, 4)));
        } finally {
            pen.dispose();
        }
    }

    private static VectorFigure sample(FigureLayer layer, Cell owner) {
        var bounds = new WorldBounds(owner.x(), owner.y() - 1.0, owner.x() + 1.0, owner.y() + 1.0);
        return new VectorFigure(layer, owner, 100, 0, owner.x() + .5, owner.y() + .5,
                owner.y() + .5, 1, 0, bounds);
    }
}
