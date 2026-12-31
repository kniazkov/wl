package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

/** Силуэт рогоза: задние листья, длинные стебли с початками, передние листья. */
final class SwampTuftGeometry {
    private static final int[] GREENS = {0x235530, 0x2d642e, 0x407f33, 0x4d8930, 0x73a43c, 0x90b949};
    private final SwampTuft tuft;
    private final double lean;
    private final SwampRandom random;

    SwampTuftGeometry(SwampTuft tuft, SwampRandom random) {
        this.tuft = tuft;
        this.random = random;
        lean = .78 * Math.sin(.081 * tuft.x() + .046 * tuft.y()) + .31;
    }

    Layers build() {
        var shadows = new ArrayList<SwampTuftShape>(2);
        var back = new ArrayList<SwampTuftShape>(9);
        var front = new ArrayList<SwampTuftShape>(7);
        var leaves = new Path2D.Double();
        shadows.add(new SwampTuftShape(0x1c492b, .38f, 0, groundShadow()));
        for (int n = 0; n < 16; n++) {
            var blade = blade(n, leaves);
            (n < 9 ? back : front).add(blade);
        }
        shadows.add(new SwampTuftShape(0x16462e, .26f, 0, leaves));
        for (int n = 0; n < tuft.heads(); n++) {
            head(n, back);
        }
        back.addAll(front);
        return new Layers(List.copyOf(shadows), List.copyOf(back));
    }

    private Path2D.Double groundShadow() {
        var path = new Path2D.Double();
        move(path, -3, .1);
        quad(path, 1, -1.85, 9, 1.25);
        quad(path, 6, 2.25, -3, .1);
        path.closePath();
        return path;
    }

    private SwampTuftShape blade(int n, Path2D.Double shadow) {
        double u = random.next() * 2 - 1;
        double reach = u * (2 + random.next() * 4.6) + lean;
        double height = (tuft.heads() > 0 ? 10.7 : 6.9) * (.5 + random.next() * .72)
                * (1 - .36 * Math.abs(u));
        double base = u * 1.72;
        double tip = base + reach;
        double arch = (Math.abs(u) > .6 ? .49 : .14) * height;
        var path = new Path2D.Double();
        move(path, base, .2);
        quad(path, base + reach * .17, -height - arch, tip, -height * .89);
        quad(path, base + reach * .32 + .63, -height - arch * .61, base + .79, .23);
        path.closePath();
        int color = Math.min(5, (int) (random.next() * 3) + (n > 8 ? 2 : 0) + (u < 0 ? 1 : 0));
        bladeShadow(shadow, base, height, reach);
        return new SwampTuftShape(GREENS[color], 1, 0, path);
    }

    private void bladeShadow(Path2D.Double path, double base, double height, double reach) {
        move(path, base, .36);
        // В SVG две относительные стороны округляются отдельно.
        relative(path, (height * .57 + reach * .32) * tuft.scale(), (.54 + height * .13) * tuft.scale());
        relative(path, (-height * .54 - reach * .32) * tuft.scale(), -height * .14 * tuft.scale());
        path.closePath();
    }

    private void head(int n, List<SwampTuftShape> shapes) {
        double spread = n - (tuft.heads() - 1) * .5;
        double base = spread * .82;
        double u = spread * 2.43 + lean + (random.next() - .5) * 1.27;
        double height = 10.6 + random.next() * 3.35 - .88 * Math.abs(spread);
        double rise = 3.1 + random.next() * 1.56;
        double tilt = (u - base) * .21;
        var stem = new Path2D.Double();
        move(stem, base, .12);
        quad(stem, base + .62 * (u - base), -height * .55, u, -height);
        line(stem, u + tilt * 1.46, -height - rise - 1.35);
        stroke(shapes, 0x304c22, .71, stem, 1);
        stroke(shapes, 0x72913b, .3, stem, 1);
        var ear = new Path2D.Double();
        move(ear, u, -height);
        line(ear, u + tilt, -height - rise);
        stroke(shapes, 0x44291b, 1.68, ear, 1);
        stroke(shapes, 0x6d4025, 1.19, ear, 1);
        var glint = new Path2D.Double();
        move(glint, u - .41, -height - .43);
        line(glint, u + tilt - .38, -height - rise + .08);
        stroke(shapes, 0xa57647, .4, glint, .91f);
    }

    private void stroke(List<SwampTuftShape> shapes, int color, double width, Path2D.Double path, float alpha) {
        shapes.add(new SwampTuftShape(color, alpha, (float) round(width * tuft.scale()), path));
    }

    private void move(Path2D.Double path, double x, double y) {
        path.moveTo(x(x), y(y));
    }

    private void line(Path2D.Double path, double x, double y) {
        path.lineTo(x(x), y(y));
    }

    private void quad(Path2D.Double path, double cx, double cy, double x, double y) {
        path.quadTo(x(cx), y(cy), x(x), y(y));
    }

    private static void relative(Path2D.Double path, double dx, double dy) {
        var start = path.getCurrentPoint();
        path.lineTo(start.getX() + round(dx), start.getY() + round(dy));
    }

    private double x(double value) {
        return round(tuft.x() + tuft.scale() * value);
    }

    private double y(double value) {
        return round(tuft.y() + tuft.scale() * value);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    record Layers(List<SwampTuftShape> shadows, List<SwampTuftShape> plants) {
    }
}
