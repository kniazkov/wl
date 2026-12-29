package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.core.map.WorldMap;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Path2D;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Линия берега проходит через середины общих сторон воды и суши. Углы скругляются только на рисунке. */
final class Coast {
    private static final int HALF = TILE / 2;
    private final WorldMap map;

    Coast(WorldMap map) {
        this.map = map;
    }

    void draw(Graphics2D g, Rectangle visible) {
        draw(g, visible, false);
    }

    void draw(Graphics2D g, Rectangle visible, boolean riverOnly) {
        var shore = new Path2D.Double();
        for (int y = visible.y; y <= visible.y + visible.height; y++) {
            for (int x = visible.x; x <= visible.x + visible.width; x++) {
                corner(g, shore, x, y, riverOnly);
            }
        }
        g.setColor(new Color(0x774E3D));
        g.setStroke(new BasicStroke(4));
        g.draw(shore);
        g.setColor(new Color(0xFFE5AE));
        g.setStroke(new BasicStroke(2));
        g.draw(shore);
    }

    private Terrain at(int x, int y) {
        int last = map.size() - 1;
        return map.terrain(new Cell(Math.clamp(x, 0, last), Math.clamp(y, 0, last)));
    }

    private void corner(Graphics2D g, Path2D path, int x, int y, boolean riverOnly) {
        var nw = at(x - 1, y - 1);
        var ne = at(x, y - 1);
        var sw = at(x - 1, y);
        var se = at(x, y);
        if (riverOnly && containsWater(nw, ne, sw, se)) {
            // В смешанном углу оставляем только половины настоящих
            // RIVER/суша сторон. Старой линии поперёк устья и заливки
            // угла открытой воды больше нет.
            riverCorner(path, new Cell(x * TILE, y * TILE), nw, ne, sw, se);
            return;
        }
        int mask = bit(nw) | (bit(ne) << 1) | (bit(sw) << 2) | (bit(se) << 3);
        if (mask == 0 || mask == 15) {
            return;
        }
        int px = x * TILE;
        int py = y * TILE;
        if (Integer.bitCount(mask) == 2) {
            straight(path, mask, px, py);
            return;
        }
        int isolated = Integer.bitCount(mask) == 1 ? mask : 15 ^ mask;
        rounded(g, path, new Cell(px, py), isolated, Tiles.color(isolated == 1 ? se : nw));
    }

    private static void rounded(Graphics2D g, Path2D path, Cell point, int isolated, Color color) {
        int px = point.x();
        int py = point.y();
        int dx = (isolated & 5) == 0 ? HALF : -HALF;
        int dy = isolated < 4 ? -HALF : HALF;
        var cut = new Path2D.Double();
        cut.moveTo(px + dx, py);
        cut.quadTo(px, py, px, py + dy);
        path.append(cut, false);
        cut.lineTo(px, py);
        cut.closePath();
        g.setColor(color);
        g.fill(cut);
    }

    private static boolean containsWater(Terrain nw, Terrain ne, Terrain sw, Terrain se) {
        return nw == Terrain.WATER || ne == Terrain.WATER || sw == Terrain.WATER || se == Terrain.WATER;
    }

    private static void riverCorner(Path2D path, Cell point,
                                    Terrain nw, Terrain ne, Terrain sw, Terrain se) {
        riverEdge(path, nw, ne, point, 0, -HALF);
        riverEdge(path, nw, sw, point, -HALF, 0);
        riverEdge(path, ne, se, point, HALF, 0);
        riverEdge(path, sw, se, point, 0, HALF);
    }

    private static void riverEdge(Path2D path, Terrain a, Terrain b, Cell point, int dx, int dy) {
        if (a == Terrain.RIVER && !b.water() || b == Terrain.RIVER && !a.water()) {
            path.moveTo(point.x(), point.y());
            path.lineTo(point.x() + dx, point.y() + dy);
        }
    }

    private int bit(Terrain type) {
        return type.water() ? 1 : 0;
    }

    private void straight(Path2D path, int mask, int x, int y) {
        if (mask != 3 && mask != 12) {
            path.moveTo(x, y - HALF);
            path.lineTo(x, y + HALF);
        }
        if (mask != 5 && mask != 10) {
            path.moveTo(x - HALF, y);
            path.lineTo(x + HALF, y);
        }
    }
}
