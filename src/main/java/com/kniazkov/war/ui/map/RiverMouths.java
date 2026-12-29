package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

/** Ограничивает новую краску вне старого русла, кроме защищённых входов в реальные устья. */
final class RiverMouths {
    private static final double DEPTH = 6.0 / RasterScale.CELL_PIXELS;
    // В ShoreProtection принудительный знак у узлов с |offset| <= 4.
    // На полпикселя шире для ближайшего отсчёта и ненулевого субпикселя.
    private static final double HALF = 4.5 / RasterScale.CELL_PIXELS;

    private RiverMouths() {
    }

    static void clip(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area) {
        var path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        path.append(new Rectangle2D.Double(area.left() - 1, area.top() - 1,
                area.right() - area.left() + 2, area.bottom() - area.top() + 2), false);
        int left = Math.clamp((int) Math.floor(area.left()), 0, geometry.size());
        int right = Math.clamp((int) Math.ceil(area.right()), 0, geometry.size());
        int top = Math.clamp((int) Math.floor(area.top()), 0, geometry.size());
        int bottom = Math.clamp((int) Math.ceil(area.bottom()), 0, geometry.size());
        boolean river = false;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                var cell = new Cell(x, y);
                if (geometry.terrain(cell) == Terrain.RIVER) {
                    river = true;
                    path.append(new Rectangle2D.Double(x, y, 1, 1), false);
                    // Каждый вход находится в центральной полосе отдельной
                    // стороны. Входы не пересекаются, EVEN_ODD вновь включает их.
                    mouths(path, geometry, cell);
                }
            }
        }
        if (river) {
            pen.clip(path);
        }
    }

    private static void mouths(Path2D path, LandscapeGeometry geometry, Cell cell) {
        int x = cell.x();
        int y = cell.y();
        for (var direction : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            var neighbor = cell.step(direction);
            if (geometry.contains(neighbor) && geometry.terrain(neighbor) == Terrain.WATER) {
                var inlet = switch (direction) {
                    case NORTH -> new Rectangle2D.Double(x + .5 - HALF, y, 2 * HALF, DEPTH);
                    case EAST -> new Rectangle2D.Double(x + 1 - DEPTH, y + .5 - HALF, DEPTH, 2 * HALF);
                    case SOUTH -> new Rectangle2D.Double(x + .5 - HALF, y + 1 - DEPTH, 2 * HALF, DEPTH);
                    case WEST -> new Rectangle2D.Double(x, y + .5 - HALF, DEPTH, 2 * HALF);
                    default -> throw new IllegalStateException("Устье не может быть диагональным");
                };
                path.append(inlet, false);
            }
        }
    }
}
