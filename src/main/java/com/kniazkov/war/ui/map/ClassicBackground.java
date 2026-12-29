package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Прежний фон карты: только география, неизменяемый атлас и линии дорог. */
final class ClassicBackground implements MapBackground {
    private final LandscapeGeometry geometry;
    private final List<RoadSegment> roads;
    private final Tiles tiles = new Tiles();
    private final Coast coast;

    ClassicBackground(WorldMap map, List<RoadSegment> roads) {
        geometry = new LandscapeGeometry(map);
        this.roads = List.copyOf(roads);
        coast = new Coast(map);
    }

    LandscapeGeometry geometry() {
        return geometry;
    }

    List<RoadSegment> roads() {
        return roads;
    }

    @Override
    public void draw(Graphics2D g, Rectangle visible) {
        terrain(g, visible, true);
        features(g, visible);
    }

    void features(Graphics2D g, Rectangle visible) {
        coast.draw(g, visible);
        roadFeatures(g, visible);
    }

    void riverCoast(Graphics2D g, Rectangle visible) {
        coast.draw(g, visible, true);
    }

    void roadFeatures(Graphics2D g, Rectangle visible) {
        // Оба штриха всей сети остаются в прежнем порядке, в том числе вне рамки кадра.
        roads(g, visible, 8, new Color(0x813F2B));
        roads(g, visible, 5, new Color(0xFFDA92));
    }

    void terrain(Graphics2D g, Rectangle area, boolean includeGround) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                var cell = new Cell(x, y);
                var terrain = geometry.terrain(cell);
                if (includeGround || !LandscapeGeometry.reliefGround(terrain)) {
                    g.drawImage(tiles.tile(terrain, x, y), x * TILE, y * TILE, null);
                }
                bridge(g, cell);
            }
        }
    }

    void otherTerrain(Graphics2D g, Rectangle area) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                var terrain = geometry.terrain(new Cell(x, y));
                if (!LandscapeGeometry.reliefGround(terrain) && terrain != Terrain.WATER) {
                    g.drawImage(tiles.tile(terrain, x, y), x * TILE, y * TILE, null);
                }
            }
        }
    }

    void bridges(Graphics2D g, Rectangle area) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                bridge(g, new Cell(x, y));
            }
        }
    }

    private void bridge(Graphics2D g, Cell cell) {
        if (geometry.hasBridge(cell)) {
            int x = cell.x();
            int y = cell.y();
            g.setColor(new Color(0x70412E));
            g.fillRect(x * TILE + 7, y * TILE + 7, 22, 22);
            g.setColor(new Color(0xCE824B));
            g.fillRect(x * TILE + 9, y * TILE + 9, 18, 18);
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

}
