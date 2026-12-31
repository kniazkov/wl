package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Одна окрашенная фигура исходного макета, с округлением к десятой доле пикселя. */
record SwampTuftShape(int rgb, float opacity, float width, Path2D.Double path) {
    void paint(Graphics2D pen) {
        pen.setColor(new Color(rgb));
        pen.setComposite(AlphaComposite.SrcOver.derive(opacity));
        if (width == 0) {
            pen.fill(path);
        } else {
            pen.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
            pen.draw(path);
        }
    }
}
