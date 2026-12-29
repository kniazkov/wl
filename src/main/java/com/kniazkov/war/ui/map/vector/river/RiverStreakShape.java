package com.kniazkov.war.ui.map.vector.river;

/** Три неокруглённых пробы русла и начальная точка оси для определения порогов. */
record RiverStreakShape(RiverStreakPoint center, RiverStreakPoint start, RiverStreakPoint mid, RiverStreakPoint end) {
    RiverStreakMark mark(RiverStreakBand band) {
        return new RiverStreakMark(band, tenth(start.x()), tenth(start.y()),
                tenth(mid.x() - mid.dy() * .88), tenth(mid.y() + mid.dx() * .88),
                tenth(end.x()), tenth(end.y()), tenth(mid.x()), tenth(mid.y()));
    }

    RiverWaveBounds bounds() {
        return mark(RiverStreakBand.DARK).bounds();
    }

    private static int tenth(double value) {
        return Math.toIntExact(Math.round(value * 10));
    }
}
