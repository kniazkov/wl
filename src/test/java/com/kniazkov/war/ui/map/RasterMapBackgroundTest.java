package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.SwingRasterFixture.edt;
import static com.kniazkov.war.ui.map.SwingRasterFixture.same;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Новый фон принадлежит странице, исполнитель — окну, старый источник не стирает новый. */
final class RasterMapBackgroundTest {
    @Test
    void lazyStandaloneAndSharedDisplayKeepSourceIdentityAcrossClosingPreviousMap() throws Exception {
        var old = new RasterMapBackground(new WorldMapBuilder(64).build(), List.of());
        var map = new WorldMapBuilder(64).terrain(new Cell(1, 1), Terrain.FOREST).build();
        var next = new RasterMapBackground(map, List.of());
        var shared = new RasterDisplay(() -> { });
        try {
            edt(() -> {
                paint(old);
                old.use(shared);
                paint(old);
                next.use(shared);
                paint(next);
                return null;
            });
            RasterAssertions.ready(shared);
            var image = edt(() -> paint(next));
            long bytes = shared.usedBytes();
            assertTrue(bytes > 0);
            edt(() -> {
                old.close();
                next.use(shared);
                return null;
            });
            same(image, edt(() -> paint(next)));
            assertEquals(bytes, shared.usedBytes());
            assertEquals(0, shared.reservedBytes());
            assertEquals(0, shared.activeCount());
        } finally {
            close(shared, old, next);
        }
    }

    private static void close(RasterDisplay shared, RasterMapBackground old, RasterMapBackground next)
            throws Exception {
        edt(() -> {
            old.close();
            next.close();
            shared.close();
            return null;
        });
        RasterAssertions.terminated(shared);
    }

    private static BufferedImage paint(MapBackground background) {
        var image = new BufferedImage(144, 108, BufferedImage.TYPE_INT_RGB);
        var pen = image.createGraphics();
        try {
            background.draw(pen, new Rectangle(0, 0, 4, 3));
        } finally {
            pen.dispose();
        }
        return image;
    }
}
