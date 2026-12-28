package com.kniazkov.war.ui.map.vector.forest;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;

/** Одна неподвижная заливка; внутренний путь не выдаётся наружу. */
final class TreePart {
    private final Color color;
    private final Path2D.Double shape;

    TreePart(Color color, TreePath path) {
        this.color = color;
        shape = path.snapshot();
    }

    Color color() {
        return color;
    }

    Rectangle2D bounds() {
        return shape.getBounds2D();
    }

    PathIterator points() {
        return shape.getPathIterator(null);
    }

    void draw(Graphics2D graphics) {
        graphics.setColor(color);
        graphics.fill(shape);
    }
}
