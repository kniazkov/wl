package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Рисует только видимый фрагмент карты. Общие линии дорог вычисляются один раз при открытии. */
final class Landscape {
    private final WorldMap map;
    private final List<RoadSegment> roads;
    private final Tiles tiles = new Tiles();
    private Landmarks landmarks;
    private final Coast coast;

    Landscape(Inspection view, List<RoadSegment> segments) {
        map = view.map();
        roads = segments;
        coast = new Coast(map);
        update(view);
    }

    void update(Inspection position) {
        landmarks = new Landmarks(position);
    }

    void draw(Graphics2D pen, Camera camera, Rectangle area, Cell selected, Iterable<StackMarker> markers) {
        var g = (Graphics2D) pen.create();
        try {
            g.clip(area);
            g.translate(camera.left(), camera.top());
            var visible = camera.visible();
            terrain(g, visible);
            coast.draw(g, visible);
            roads(g, visible, 8, new Color(0x813F2B));
            roads(g, visible, 5, new Color(0xFFDA92));
            g.setStroke(new BasicStroke(1));
            sites(g, visible);
            armies(g, visible, markers);
            highlight(g, selected);
        } finally {
            g.dispose();
        }
    }

    private void terrain(Graphics2D g, Rectangle area) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                var cell = new Cell(x, y);
                g.drawImage(tiles.tile(map.terrain(cell), x, y), x * TILE, y * TILE, null);
                if (map.hasBridge(cell)) {
                    g.setColor(new Color(0x70412E));
                    g.fillRect(x * TILE + 7, y * TILE + 7, 22, 22);
                    g.setColor(new Color(0xCE824B));
                    g.fillRect(x * TILE + 9, y * TILE + 9, 18, 18);
                }
            }
        }
    }

    private void roads(Graphics2D g, Rectangle area, int width, Color color) {
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(color);
        for (var road : roads) {
            var a = road.from();
            var b = road.to();
            if (area.contains(a.x(), a.y())) {
                g.drawLine(a.x() * TILE + 18, a.y() * TILE + 18, b.x() * TILE + 18, b.y() * TILE + 18);
            }
        }
    }

    private void sites(Graphics2D g, Rectangle visible) {
        for (var type : MapObject.Type.values()) {
            for (var site : map.objects(type)) {
                var start = site.origin();
                if (visible.contains(start.x(), start.y())) {
                    landmarks.draw(g, site);
                }
            }
        }
    }

    private void armies(Graphics2D g, Rectangle area, Iterable<StackMarker> markers) {
        for (var stack : markers) {
            var cell = stack.origin();
            if (!stack.garrison() && area.contains(cell.x(), cell.y())) {
                int x = cell.x() * TILE;
                int y = cell.y() * TILE;
                g.setColor(Ink.NIGHT);
                g.fillOval(x + 1, y + 1, 34, 34);
                g.setColor(Ink.flag(stack.owner()));
                g.fillOval(x + 3, y + 3, 30, 30);
                g.setColor(Ink.IVORY);
                g.fillOval(x + 8, y + 8, 20, 20);
                Ink.label(g, String.valueOf(stack.size()), x + 13, y + 23, 14, Ink.NIGHT);
            }
        }
    }

    private void highlight(Graphics2D g, Cell selected) {
        int size = map.objectAt(selected).map(site -> site.type().size()).orElse(1) * TILE;
        int x = selected.x() * TILE;
        int y = selected.y() * TILE;
        g.setColor(Ink.NIGHT);
        g.setStroke(new BasicStroke(5));
        g.drawRoundRect(x + 1, y + 1, size - 2, size - 2, 8, 8);
        g.setColor(Ink.IVORY);
        g.setStroke(new BasicStroke(3));
        g.drawRoundRect(x + 1, y + 1, size - 2, size - 2, 8, 8);
    }
}
