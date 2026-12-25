package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.ui.map.Camera.TILE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяем фактические границы значков при разных масштабах окна. */
final class ArmyIconsTest {
    private static final List<Double> SCALES = List.of(1.0, 1.25, 1.5, 1.75, 2.0);
    private static final Cell ORIGIN = new Cell(1, 1);
    private static final UnitCatalog TYPES = UnitCatalog.V1;
    private final ArmyIcons icons = new ArmyIcons();

    @Test
    void eachFieldIconAndNumberStayInOneTile() {
        var field = new StackMarker(ORIGIN, Side.BLACK, 8, false);
        for (double scale : SCALES) {
            int side = (int) (scale * TILE);
            var tile = new Rectangle(side, side, side, side);
            for (var type : TYPES.all()) {
                var image = render(field, type, scale);
                var bounds = bounds(image);
                assertTrue(tile.contains(bounds), () -> type.code() + " " + scale + " " + bounds);
                assertTrue(bounds.width > side / 2 && bounds.height > side / 2);
            }
        }
    }

    @Test
    void fieldCountChangesOnlyInTheTopRightCorner() {
        var single = render(new StackMarker(ORIGIN, Side.RED, 1, false), TYPES.knight(), 1);
        var full = render(new StackMarker(ORIGIN, Side.RED, 8, false), TYPES.knight(), 1);
        assertFalse(same(new Rectangle(TILE + TILE / 2, TILE, TILE / 2, TILE / 2), single, full));
        assertTrue(same(new Rectangle(TILE, TILE, TILE / 2, TILE), single, full));
        assertTrue(same(new Rectangle(TILE, TILE + TILE / 2, TILE, TILE / 2), single, full));
    }

    @Test
    void changingTheNumberLeavesTheGarrisonInTheCenter() {
        var one = new StackMarker(ORIGIN, Owner.NEUTRAL, 1, true);
        var full = new StackMarker(ORIGIN, Owner.NEUTRAL, 32, true);
        for (double scale : SCALES) {
            var alone = render(one, TYPES.archer(), scale);
            var many = render(full, TYPES.archer(), scale);
            var other = render(full, TYPES.elephant(), scale);
            int side = (int) (scale * TILE);
            int start = (int) ((2 * TILE - 14) * scale);
            int size = (int) (28 * scale);
            var center = new Rectangle(start, start, size, size);
            var corner = new Rectangle(2 * side, side, side, side);
            assertTrue(new Rectangle(side, side, 2 * side, 2 * side).contains(bounds(many)));
            assertTrue(same(center, alone, many), () -> "Число перекрывает фигуру при масштабе " + scale);
            assertFalse(same(center, many, other));
            assertFalse(same(corner, alone, many));
            assertEquals(0, many.getRGB(side + 5, side + 5));
        }
    }

    private BufferedImage render(StackMarker marker, UnitType type, double scale) {
        var image = new BufferedImage(6 * TILE, 6 * TILE, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        try {
            g.scale(scale, scale);
            Ink.smooth(g);
            icons.draw(g, marker, type);
        } finally {
            g.dispose();
        }
        return image;
    }

    private Rectangle bounds(BufferedImage image) {
        var area = new Rectangle(0, 0, -1, -1);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != 0) {
                    area.add(new Rectangle(x, y, 1, 1));
                }
            }
        }
        return area;
    }

    private boolean same(Rectangle box, BufferedImage a, BufferedImage b) {
        return Arrays.equals(a.getRGB(box.x, box.y, box.width, box.height, null, 0, box.width),
                b.getRGB(box.x, box.y, box.width, box.height, null, 0, box.width));
    }
}
