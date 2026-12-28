package com.kniazkov.war.ui.map.vector.water;

/** Полуоткрытый диапазон клеток-владельцев фигур рабочего блока. */
record WaveOwners(int left, int top, int right, int bottom) {
    int count() {
        return Math.multiplyExact(right - left, bottom - top);
    }
}
