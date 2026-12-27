package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MountainRenderHighPeakTest {
    @Test
    void completeHighPeakFromDifferentOwnerRemainsIdenticalInCroppedNeighborBlock() {
        var cones = List.of(new MountainCone(584, 600, 68.6, 37.3, .4));
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64)
                .terrain(new Cell(16, 16), Terrain.MOUNTAINS).build());
        var field = new MountainField(new MountainDomain(64, 64), cones, new MountainIndex(64, cones),
                MountainNoise.world());
        var renderer = new MountainRenderer(new MountainProjector(field),
                new MountainMasker(new MountainTerrain(geometry, List.of())));
        assertTrue(renderer.mayDraw(renderer.plan(new WorldBounds(530 / 36.0, 500 / 36.0, 16, 16))));
        var full = render(renderer, 530, 500, 640, 650);
        var crop = render(renderer, 530, 500, 576, 576);
        int count = 0;
        for (int y = 0; y < crop.getHeight(); y++) {
            for (int x = 0; x < crop.getWidth(); x++) {
                int color = crop.getRGB(x, y);
                assertEquals(full.getRGB(x, y), color);
                count += color != 0 ? 1 : 0;
            }
        }
        // В соседнем блоке нет владельца вершины; однако его передний
        // склон и контакт действительно попадают в область, не только фон.
        assertTrue(count > 50);
        var again = render(renderer, 530, 500, 576, 576);
        for (int y = 0; y < crop.getHeight(); y++) {
            for (int x = 0; x < crop.getWidth(); x++) {
                assertEquals(crop.getRGB(x, y), again.getRGB(x, y));
            }
        }
    }

    @Test
    void omittedFarRegionReallyHasNoProjectionOrContactOrScree() {
        var geometry = new LandscapeGeometry(new WorldMapBuilder(64)
                .terrain(new Cell(16, 16), Terrain.MOUNTAINS).build());
        var renderer = new MountainRenderer(new MountainTerrain(geometry, List.of()));
        var area = new WorldBounds(0, 0, 2, 2);
        assertFalse(renderer.mayDraw(renderer.plan(area)));
        var image = render(renderer, 0, 0, 72, 72);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                assertEquals(0, image.getRGB(x, y));
            }
        }
    }

    private static BufferedImage render(MountainRenderer renderer, int left, int top, int right, int bottom) {
        int margin = 16;
        var world = new WorldBounds((left - margin) / 36.0, (top - margin) / 36.0,
                (right + margin) / 36.0, (bottom + margin) / 36.0);
        var image = new BufferedImage(right - left + 2 * margin, bottom - top + 2 * margin,
                BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.translate(margin - left, margin - top);
            g.scale(36, 36);
            renderer.draw(g, renderer.plan(world));
        } finally {
            g.dispose();
        }
        return image.getSubimage(margin, margin, right - left, bottom - top);
    }
}
