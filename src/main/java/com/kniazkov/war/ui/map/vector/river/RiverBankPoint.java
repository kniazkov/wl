package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.WaveRandom;

/** Мировой центр испытания, jitter и касательная градиента кромки. */
record RiverBankPoint(int x, int y, double distance, double inland, double hill, double stone, double wood,
                      double u, double v, double tx, double ty) {
    static RiverBankPoint at(RiverBankSamples field, int x, int y, double d, WaveRandom random) {
        double u = x + random.next() - .5;
        double v = y + random.next() - .5;
        double a = (double) field.distance(x + 1, y) - field.distance(x - 1, y);
        double c = (double) field.distance(x, y + 1) - field.distance(x, y - 1);
        double norm = Math.hypot(a, c);
        norm = norm == 0 ? 1 : norm;
        return new RiverBankPoint(x, y, d, field.inland(x, y), field.hill(x, y), field.stone(x, y),
                field.wood(x, y), u, v, c / norm, -a / norm);
    }

    double guardX() {
        return x + 4.0;
    }

    double guardY() {
        return y + 4.0;
    }
}
