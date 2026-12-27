package com.kniazkov.war.ui.map.vector.meadow;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Композиция локальных контуров в логических пикселях; используется единожды при сборке каталога. */
final class DetailBuilder {
    private final List<DetailPart> parts = new ArrayList<>();
    private int shadows;

    void fill(Shape shape, int rgb) {
        fill(shape, rgb, 255);
    }

    void fill(Shape shape, int rgb, int alpha) {
        parts.add(new DetailPart(shape, new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, alpha)));
    }

    void fill(Shape shape, int rgb, int alpha, AffineTransform transform) {
        fill(transform.createTransformedShape(shape), rgb, alpha);
    }

    void oval(double x, double y, double rx, double ry, int rgb, int alpha) {
        fill(new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry), rgb, alpha);
    }

    void shadow(double radius) {
        oval(0.6, 0.35, radius, round(radius * 0.32), 0x244C2C, 64);
        shadows++;
    }

    void shadow(Shape shape, double width, AffineTransform transform) {
        fill(stroke(shape, width), 0x567737, 255, transform);
        shadows++;
    }

    MeadowDetail build() {
        return new MeadowDetail(List.copyOf(parts), shadows);
    }

    static Shape stroke(Shape shape, double width) {
        // SVG stroke-linecap=round; штрих переводим в полный контур, поэтому его границы не теряются.
        var stroke = new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER, 4);
        return stroke.createStrokedShape(shape);
    }

    static Shape polygon(double... coordinates) {
        var path = new Path2D.Double();
        path.moveTo(coordinates[0], coordinates[1]);
        for (int i = 2; i < coordinates.length; i += 2) {
            path.lineTo(coordinates[i], coordinates[i + 1]);
        }
        path.closePath();
        return path;
    }

    static AffineTransform placement(double x, double y, double scale, double degrees) {
        var result = AffineTransform.getTranslateInstance(round(x), round(y));
        result.rotate(Math.toRadians(round(degrees)));
        result.scale(round(scale), round(scale));
        return result;
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
