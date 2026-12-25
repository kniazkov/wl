package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.ui.desk.Ink;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

import static com.kniazkov.war.ui.map.Camera.TILE;

/** Следы только оставшейся части маршрута. Остановка у цели требует отдельного действия. */
final class Routes {
    private final WorldMap map;

    Routes(WorldMap map) {
        this.map = map;
    }

    void draw(Graphics2D pen, Rectangle area, Camera camera, List<OrderView> orders) {
        var g = (Graphics2D) pen.create();
        try {
            g.clip(area);
            g.translate(camera.left(), camera.top());
            for (var entry : orders) {
                drawPath(g, entry.order());
            }
        } finally {
            g.dispose();
        }
    }

    void trail(Graphics2D pen, Rectangle area, Camera camera, List<Cell> path) {
        var g = (Graphics2D) pen.create();
        try {
            g.clip(area);
            g.translate(camera.left(), camera.top());
            for (int i = 0; i < path.size(); i++) {
                var cell = path.get(i);
                int x = cell.x() * TILE + TILE / 2;
                int y = cell.y() * TILE + TILE / 2;
                g.setColor(Ink.NIGHT);
                g.fillOval(x - 5, y - 5, 10, 10);
                if (i == path.size() - 1) {
                    g.setColor(Color.WHITE);
                    g.fillOval(x - 4, y - 4, 8, 8);
                }
            }
        } finally {
            g.dispose();
        }
    }

    private void drawPath(Graphics2D g, MoveOrder order) {
        for (int i = order.cursor(); i < order.route().size(); i++) {
            var cell = order.route().get(i);
            boolean last = i == order.route().size() - 1;
            int half = map.objectAt(cell).map(site -> site.type().size()).orElse(1) * TILE / 2;
            int x = cell.x() * TILE + half;
            int y = cell.y() * TILE + half;
            if (last && order.goal().awaiting()) {
                target(g, x, y);
            } else {
                int r = last ? 7 : 4;
                g.setColor(Ink.NIGHT);
                g.fillOval(x - r - 2, y - r - 2, 2 * r + 4, 2 * r + 4);
                g.setColor(last ? Color.WHITE : Ink.GOLD);
                g.fillOval(x - r, y - r, 2 * r, 2 * r);
            }
        }
    }

    private void target(Graphics2D g, int x, int y) {
        g.setColor(Ink.NIGHT);
        g.fillOval(x - 16, y - 16, 32, 32);
        g.setColor(new Color(0xAE3536));
        g.fillOval(x - 14, y - 14, 28, 28);
        g.setColor(Ink.IVORY);
        g.setStroke(new BasicStroke(3));
        g.drawLine(x - 8, y - 8, x + 8, y + 8);
        g.drawLine(x - 8, y + 8, x + 8, y - 8);
        g.drawLine(x - 9, y + 2, x - 2, y + 9);
        g.drawLine(x + 2, y + 9, x + 9, y + 2);
    }
}
