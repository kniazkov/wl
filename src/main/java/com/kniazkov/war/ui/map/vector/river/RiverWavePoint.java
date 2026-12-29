package com.kniazkov.war.ui.map.vector.river;

/** Отсчёт водной поверхности и канонической касательной в точке испытания. */
record RiverWavePoint(double distance, double inland, double dx, double dy, boolean river) {
    boolean oriented() {
        return river || inland > .4;
    }
}
