package com.kniazkov.war.ui.map.vector.forest;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Исходная многослойная округлая листва с отдельными пятнами света. */
final class OakShape {
    private final TreeRandom random;
    private final List<Color> palette;
    private final TreeParts parts = new TreeParts();

    OakShape(TreeRandom random, List<Color> palette) {
        this.random = random;
        this.palette = palette;
    }

    TreeSample build() {
        parts.add(palette.getFirst(), tuft(.2, -8.5, 7.7, 7, 32));
        var blobs = new ArrayList<Blob>(12);
        for (int i = 0; i < 9; i++) {
            double angle = i * .698 + random.next() * .25;
            blobs.add(new Blob(Math.cos(angle) * 5, -9 + Math.sin(angle) * 4.5,
                    2.7 + random.next() * 1.48));
        }
        blobs.add(new Blob(1, -8, 4.4));
        blobs.add(new Blob(-2.4, -9.8, 4.3));
        blobs.add(new Blob(.6, -12, 4.3));
        for (var blob : blobs) {
            layer(blob);
        }
        return parts.build(false);
    }

    private TreePath tuft(double x, double y, double width, double height, int count) {
        var path = new TreePath();
        for (int i = 0; i < count; i++) {
            double angle = i * 6.2832 / count;
            double k = (i % 2 == 1 ? .83 : 1.01) * (.89 + random.next() * .22);
            double px = x + Math.cos(angle) * width * k;
            double py = y + Math.sin(angle) * height * k;
            if (i == 0) {
                path.move(px, py);
            } else {
                path.line(px, py);
            }
        }
        return path.close();
    }

    private void layer(Blob blob) {
        double x = blob.x();
        double y = blob.y();
        double radius = blob.r();
        int light = Math.clamp((int) Math.round(1.6 - (.76 * x + y + 9) * .33 + random.next() * .8), 0, 4);
        // Порядок и число обращений к генератору совпадают с oak(): сначала три
        // силуэта листового облака, затем два цвета мелких бликов поверх них.
        parts.add(palette.get(Math.max(0, light - 1)), tuft(x, y, radius, radius * .93, 24));
        parts.add(palette.get(light), tuft(x - radius * .13, y - radius * .2, radius * .88, radius * .77, 22));
        parts.add(palette.get(light + 1), tuft(x - radius * .26, y - radius * .4, radius * .69, radius * .53, 18));
        flecks(blob, light);
    }

    private void flecks(Blob blob, int light) {
        var normal = new TreePath();
        var bright = new TreePath();
        for (int k = 0; k < 11; k++) {
            double angle = random.next() * 4 + 2.18;
            double b = random.next() * .76;
            double r = blob.r();
            double x = blob.x() - r * .25 + Math.cos(angle) * b * r;
            double y = blob.y() - r * .31 + Math.sin(angle) * b * r;
            double size = .22 + random.next() * .54;
            var path = k < 8 ? normal : bright;
            path.move(x - size, y).relative(size * .85, -size * .75).relative(size * .87, size * .3)
                    .relative(-size * .82, size * .64).close();
        }
        parts.add(palette.get(light + 2), normal);
        parts.add(palette.get(light + 3), bright);
    }

    private record Blob(double x, double y, double r) {
    }
}
