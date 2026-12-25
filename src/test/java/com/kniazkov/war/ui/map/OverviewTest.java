package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.setup.map.WorldMapBuilder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.engine.visibility.PositionInspection;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Дороги, переправы и отметки в готовом изображении миникарты. */
final class OverviewTest {
    private static final Cell BRIDGE = new Cell(8, 8);
    private static final Cell ALONE = new Cell(12, 12);
    private static final Cell DIAGONAL = new Cell(9, 9);

    @Test
    void roadsRemainVisibleAcrossModesSizesAndChangesOfPosition() {
        for (int size : List.of(64, 128, 256)) {
            var map = new WorldMapBuilder(size).terrain(BRIDGE, Terrain.RIVER).bridge(BRIDGE)
                    .road(new Cell(7, 8)).road(DIAGONAL).road(new Cell(10, 10)).road(ALONE).build();
            var view = new PositionInspection(new WorldState(map), Side.RED);
            var overview = new Overview(view, RoadSegment.on(map));
            for (var mode : Overview.Mode.values()) {
                overview.select(mode);
                overview.update(view);
                var result = render(size, overview);
                var plain = pixel(result, size, new Cell(14, 14));
                assertNotEquals(plain, pixel(result, size, ALONE));
                assertNotEquals(plain, pixel(result, size, DIAGONAL));
                assertEquals(plain, pixel(result, size, new Cell(11, 11)));
                var bridge = pixel(result, size, BRIDGE);
                if (mode == Overview.Mode.ARMIES) {
                    assertEquals(bridge.getRed(), bridge.getGreen());
                    assertEquals(bridge.getGreen(), bridge.getBlue());
                } else {
                    assertNotEquals(Tiles.color(Terrain.RIVER), bridge);
                }
            }
        }
    }

    @Test
    void roadDoesNotObscureTheArmyAndReturnsWhenItLeaves() {
        var map = new WorldMapBuilder(64).road(BRIDGE).road(new Cell(7, 8)).road(new Cell(9, 8)).build();
        var world = new WorldState(map);
        var empty = new PositionInspection(world, Side.RED);
        var overview = new Overview(empty, RoadSegment.on(map));
        overview.select(Overview.Mode.ARMIES);
        var road = pixel(render(64, overview), 64, BRIDGE);
        var troops = world.troops().add(UnitCatalog.V1.spearman(), Side.RED, BRIDGE);
        overview.update(new PositionInspection(troops.state(), Side.RED));
        var army = pixel(render(64, overview), 64, BRIDGE);
        assertNotEquals(road, army);
        assertNotEquals(army.getRed(), army.getGreen());
        overview.update(empty);
        assertEquals(road, pixel(render(64, overview), 64, BRIDGE));
    }

    private Color pixel(BufferedImage result, int size, Cell cell) {
        int step = Camera.MINI / size;
        return new Color(result.getRGB(cell.x() * step + step / 2, cell.y() * step + step / 2));
    }

    private BufferedImage render(int size, Overview overview) {
        var image = new BufferedImage(Camera.MINI, Camera.MINI, BufferedImage.TYPE_INT_RGB);
        var camera = new Camera(size, new Cell(size / 2, size / 2));
        camera.fit(864, 504);
        var g = image.createGraphics();
        try {
            overview.draw(g, camera, 0, 0);
        } finally {
            g.dispose();
        }
        return image;
    }
}
