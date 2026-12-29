package com.kniazkov.war.ui.map.vector.river;

/** Численные пороги из исходной поверхности, не цвет уже отрисованного пикселя. */
record RiverStreakSample(double distance, double inland, double hill, double stone) {
    boolean wet() {
        return distance >= 1.6 && inland >= .28;
    }

    double rapids() {
        return stone + hill * .4;
    }
}
