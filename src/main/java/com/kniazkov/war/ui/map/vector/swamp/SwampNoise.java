package com.kniazkov.war.ui.map.vector.swamp;

/** Одна общая таблица шума от мирового seed, без локальной привязки к растру. */
final class SwampNoise {
    static final int BYTES = 65536 * Float.BYTES;
    private final float[] random = new float[65536];

    SwampNoise(SwampRandom source) {
        for (int k = 0; k < random.length; k++) {
            random[k] = (float) (source.next() * 2 - 1);
        }
    }

    double at(double x, double y) {
        int i = (int) Math.floor(x);
        int j = (int) Math.floor(y);
        int k = (i & 255) + 256 * (j & 255);
        double a = x - i;
        double b = y - j;
        a *= a * (3 - 2 * a);
        b *= b * (3 - 2 * b);
        return (1 - b) * ((1 - a) * random[k] + a * random[(k + 1) & 65535])
                + b * ((1 - a) * random[(k + 256) & 65535] + a * random[(k + 257) & 65535]);
    }
}
