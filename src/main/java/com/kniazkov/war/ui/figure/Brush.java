package com.kniazkov.war.ui.figure;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/** Общие краски, контуры и грани в координатах 96 × 96. */
record Brush(Graphics2D pen, Color flag) {
    static final Color INK = new Color(0x172C39);
    static final Color LIGHT = new Color(0xFFFCED);
    static final Color STEEL = new Color(0xA6BCCA);
    static final Color SLATE = new Color(0x52687C);
    static final Color GOLD = new Color(0xFFCD60);
    static final Color OCHRE = new Color(0xCB793D);
    static final Color LEATHER = new Color(0x874737);
    static final Color SKIN = new Color(0xFFBB81);
    private static final BasicStroke EDGE = stroke(3.6f);

    private static BasicStroke stroke(float width) {
        return new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    void shape(Color fill, int... points) {
        var path = path(points);
        path.closePath();
        paint(path, fill);
    }

    void facet(Color fill, int... points) {
        pen.setColor(fill);
        pen.fill(path(points));
    }

    void line(Color color, int width, int... points) {
        pen.setColor(color);
        pen.setStroke(stroke(width));
        pen.draw(path(points));
    }

    void disk(Color fill, int x, int y, int radius) {
        paint(new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius), fill);
    }

    private void paint(Shape shape, Color color) {
        pen.setColor(color);
        pen.fill(shape);
        pen.setColor(INK);
        pen.setStroke(EDGE);
        pen.draw(shape);
    }

    private Path2D path(int[] points) {
        var path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        return path;
    }

    void mirror() {
        pen.translate(96, 0);
        pen.scale(-1, 1);
    }

    void mantle() {
        shape(flag, 10, 78, 16, 62, 36, 52, 60, 52, 80, 62, 86, 78, 66, 87, 48, 92, 30, 87);
        facet(flag.darker(), 48, 64, 75, 62, 58, 83, 80, 75, 65, 85, 48, 90);
        line(GOLD, 3, 17, 74, 22, 65, 32, 60);
        line(INK, 4, 28, 83, 32, 74);
        line(INK, 4, 68, 83, 64, 74);
    }

    void jewel() {
        shape(GOLD, 48, 69, 56, 78, 48, 88, 40, 78);
        facet(LIGHT, 48, 73, 48, 83, 44, 78);
    }

    void eyes(Color color) {
        for (int i = 0; i < 2; i++) {
            shape(color, 29, 39, 43, 44, 39, 49, 32, 48);
            mirror();
        }
    }
}
