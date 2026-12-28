package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/** Один неизменяемый векторный образец, общий для множества мировых фигур. */
final class PatchSample {
    private static final int POINTS = 14;
    private final PatchKind kind;
    private final int color;
    private final Shape shape;
    private final Color tint;
    private final double rx;
    private final double ry;

    PatchSample(PatchKind kind, int color, int variant) {
        this.kind = kind;
        this.color = color;
        var random = new MeadowRandom(0x51a9bd2L + kind.ordinal() * 99173L + variant * 1664525L);
        rx = kind.radiusX(random);
        ry = kind.radiusY(random);
        tint = kind.color(color);
        if (kind == PatchKind.IRREGULAR) {
            shape = irregular(random, rx, ry);
        } else {
            shape = new Ellipse2D.Double(-rx, -ry, 2 * rx, 2 * ry);
        }
    }

    private static Shape irregular(MeadowRandom random, double rx, double ry) {
        var x = new double[POINTS];
        var y = new double[POINTS];
        for (int i = 0; i < POINTS; i++) {
            double angle = i * 2 * Math.PI / POINTS;
            double radius = random.between(0.72, 1.27);
            x[i] = rx * radius * Math.cos(angle);
            y[i] = ry * radius * Math.sin(angle);
        }
        var path = new Path2D.Double();
        path.moveTo((x[POINTS - 1] + x[0]) / 2, (y[POINTS - 1] + y[0]) / 2);
        for (int i = 0; i < POINTS; i++) {
            int next = (i + 1) % POINTS;
            path.quadTo(x[i], y[i], (x[i] + x[next]) / 2, (y[i] + y[next]) / 2);
        }
        path.closePath();
        return path;
    }

    PatchKind kind() {
        return kind;
    }

    int color() {
        return color;
    }

    MeadowGradient gradient(VectorFigure figure, RasterScratch scratch) {
        return new MeadowGradient(tint, rx, ry, figure, scratch);
    }

    Shape shape() {
        return shape;
    }

    AffineTransform transform(VectorFigure figure) {
        return transform(figure.x(), figure.y(), figure.scale(), figure.rotation());
    }

    WorldBounds bounds(double x, double y, double scale, double angle) {
        var bounds = transform(x, y, scale, angle).createTransformedShape(shape).getBounds2D();
        // Контрольные точки кривых дают консервативный полный прямоугольник.
        return new WorldBounds(bounds.getMinX(), bounds.getMinY(), bounds.getMaxX(), bounds.getMaxY());
    }

    private static AffineTransform transform(double x, double y, double scale, double angle) {
        var transform = AffineTransform.getTranslateInstance(x, y);
        transform.rotate(angle);
        transform.scale(scale, scale);
        return transform;
    }
}
