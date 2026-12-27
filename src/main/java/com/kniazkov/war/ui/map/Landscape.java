package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Общий кадр карты: камера, неизменяемый фон и актуальные игровые отметки. */
final class Landscape {
    private final WorldMap map;
    private final MapBackground background;
    private final ArmyIcons icons = new ArmyIcons();
    private MapStacks stacks;
    private Landmarks landmarks;

    Landscape(Inspection view, List<RoadSegment> segments) {
        this(view, new ClassicBackground(view.map(), segments));
    }

    Landscape(Inspection view, MapBackground background) {
        map = view.map();
        this.background = background;
        update(view);
    }

    void update(Inspection position) {
        landmarks = new Landmarks(position);
        stacks = new MapStacks(position);
    }

    MapStacks stacks() {
        return stacks;
    }

    void draw(Graphics2D pen, Camera camera, Rectangle area, Cell selected) {
        var g = (Graphics2D) pen.create();
        try {
            g.clip(area);
            g.translate(camera.left(), camera.top());
            var visible = camera.visible();
            background(g, visible);
            g.setStroke(new BasicStroke(1));
            sites(g, visible);
            highlight(g, selected);
            armies(g, visible);
        } finally {
            g.dispose();
        }
    }

    private void background(Graphics2D g, Rectangle visible) {
        // Фон получает уже отсечённую и смещённую систему мировых координат,
        // но не может поменять состояние пера и область видимости игровых отметок.
        var layer = (Graphics2D) g.create();
        try {
            background.draw(layer, new Rectangle(visible));
        } finally {
            layer.dispose();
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

    private void armies(Graphics2D g, Rectangle area) {
        for (var marker : stacks.markers()) {
            var cell = marker.origin();
            if (area.contains(cell.x(), cell.y())) {
                icons.draw(g, marker, stacks.leader(marker));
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
