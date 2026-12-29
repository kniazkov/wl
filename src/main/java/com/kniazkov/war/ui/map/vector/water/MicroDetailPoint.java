package com.kniazkov.war.ui.map.vector.water;

/** Вход одного принятого испытания: исходный узел, jitter, веса и единичная касательная. */
record MicroDetailPoint(int x, int y, double u, double v, double distance, double hill,
                        double stone, double wood, double tx, double ty) {
    static MicroDetailPoint at(MicroDetailSamples samples, int x, int y, double distance, WaveRandom random) {
        double u = x + random.next() - .5;
        double v = y + random.next() - .5;
        // JavaScript вычитает два Float32 как double, не как float.
        double a = (double) samples.distance().at(x + 1, y) - samples.distance().at(x - 1, y);
        double c = (double) samples.distance().at(x, y + 1) - samples.distance().at(x, y - 1);
        double length = Math.hypot(a, c);
        if (length == 0) {
            length = 1;
        }
        return new MicroDetailPoint(x, y, u, v, distance, samples.hill().at(x, y),
                samples.stone().at(x, y), samples.wood().at(x, y), c / length, -a / length);
    }

    double guardX() {
        return x + 4.0;
    }

    double guardY() {
        return y + 4.0;
    }
}
