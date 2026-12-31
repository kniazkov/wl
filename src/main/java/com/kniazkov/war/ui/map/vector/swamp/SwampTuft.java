package com.kniazkov.war.ui.map.vector.swamp;

import java.util.Comparator;

/** Одно травяное основание и его неизменяемый мировой приоритет. */
record SwampTuft(double x, double y, double scale, int heads, long priority) {
    static final Comparator<SwampTuft> ORDER = Comparator.comparingDouble(SwampTuft::y)
            .thenComparingDouble(SwampTuft::x).thenComparingLong(SwampTuft::priority);

    boolean overlaps(SwampTuft other) {
        double dx = x - other.x;
        double dy = y - other.y;
        double sum = scale + other.scale;
        return dx * dx + 1.65 * dy * dy < 8 * sum * sum;
    }
}
