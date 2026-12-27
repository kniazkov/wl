package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.BlockPosition;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisibleBlocksTest {
    @Test
    void actualCameraAndMinimapChooseOnlyVisibleBlocksBeforeNeighbors() {
        var camera = new Camera(64, new Cell(15, 8));
        camera.fit(160, 96);
        var image = new BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.translate(0.37, 0.29);
            g.scale(2, 2);
            g.scale(0.625, 0.625);
            g.clip(new Rectangle(0, 0, 160, 96));
            g.translate(camera.left(), camera.top());
            var demand = VisibleBlocks.demand(64, g, camera.visible(), RasterScale.from(g));
            assertEquals(List.of(new BlockPosition(0, 0), new BlockPosition(1, 0)), demand.visible());
            assertEquals(List.of(new BlockPosition(2, 0), new BlockPosition(0, 1),
                    new BlockPosition(1, 1), new BlockPosition(2, 1)), demand.neighbors());
            g.translate(-camera.left(), -camera.top());
            camera.navigate(255, 255);
            g.translate(camera.left(), camera.top());
            var corner = VisibleBlocks.demand(64, g, camera.visible(), RasterScale.from(g));
            assertEquals(List.of(new BlockPosition(3, 3)), corner.visible());
            assertEquals(List.of(new BlockPosition(3, 2), new BlockPosition(2, 3),
                    new BlockPosition(2, 2)), corner.neighbors());
        } finally {
            g.dispose();
        }
    }

    @Test
    void noClipUsesCameraAreaAndOutsideClipDoesNotRequestWorld() {
        var image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            var area = new Rectangle(16, 16, 1, 1);
            var demand = VisibleBlocks.demand(64, g, area, RasterScale.from(g));
            assertEquals(List.of(new BlockPosition(1, 1)), demand.visible());
            assertEquals(8, demand.neighbors().size());
            g.clip(new Rectangle(-500, -500, 10, 10));
            var outside = VisibleBlocks.demand(64, g, area, RasterScale.from(g));
            assertTrue(outside.visible().isEmpty());
            assertTrue(outside.neighbors().isEmpty());
        } finally {
            g.dispose();
        }
    }
}
