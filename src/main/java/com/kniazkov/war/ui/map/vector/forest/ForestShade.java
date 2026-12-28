package com.kniazkov.war.ui.map.vector.forest;

/** Три точных остановки radialGradient wl-shade исходного forest.html. */
final class ForestShade {
    private static final double MIDDLE = .54;

    private ForestShade() {
    }

    static int pixel(double radius) {
        if (radius >= 1) {
            return 0;
        }
        if (radius <= MIDDLE) {
            return interpolate(radius / MIDDLE, 0x0c261c, 0x162e1c, .68, .36);
        }
        return interpolate((radius - MIDDLE) / (1 - MIDDLE), 0x162e1c, 0x20381b, .36, 0);
    }

    private static int interpolate(double t, int from, int to, double alphaFrom, double alphaTo) {
        // SVG по умолчанию интерполирует sRGB и непрозрачность независимо.
        // ColorModel краски непреумноженный; SRC_OVER выполнит сам Java2D.
        int alpha = (int) Math.round(255 * (alphaFrom + (alphaTo - alphaFrom) * t));
        int red = channel(t, from, to, 16);
        int green = channel(t, from, to, 8);
        int blue = channel(t, from, to, 0);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(double t, int from, int to, int shift) {
        int a = from >>> shift & 255;
        int b = to >>> shift & 255;
        return (int) Math.round(a + (b - a) * t);
    }
}
