package com.kniazkov.war.ui.map.vector.river;

/** Поворот округлённых относительных координат вокруг общего центра испытания. */
record RiverWaveAxis(int x, int y, double dx, double dy, boolean inland) {
    static RiverWaveAxis of(double x, double y, RiverWavePoint sample, boolean original) {
        boolean oriented = !original && sample.oriented();
        return new RiverWaveAxis(tenth(x), tenth(y), oriented ? sample.dx() : 1,
                oriented ? sample.dy() : 0, oriented);
    }

    int horizontal(int u, int v) {
        return Math.toIntExact(Math.round(x + (u - x) * dx - (v - y) * dy));
    }

    int vertical(int u, int v) {
        return Math.toIntExact(Math.round(y + (u - x) * dy + (v - y) * dx));
    }

    private static int tenth(double coordinate) {
        return Math.toIntExact(Math.round(coordinate * 10));
    }
}
