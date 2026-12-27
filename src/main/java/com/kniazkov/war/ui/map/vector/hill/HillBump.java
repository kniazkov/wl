package com.kniazkov.war.ui.map.vector.hill;

/** Один главный бугор или отрог. Координаты и высоты — логические пиксели макета. */
record HillBump(double x, double y, double inverseWidth, double inverseHeight,
                double cosine, double sine, double amplitude, double margin) {
    static HillBump of(double x, double y, double width, double height, double angle, double amplitude) {
        // Этот индексный запас из макета превосходит sqrt(12)*r + максимальное смещение warp.
        double margin = Math.max(width, height) * 3.25 + 6;
        return new HillBump(x, y, 1 / (width * width), 1 / (height * height),
                Math.cos(angle), Math.sin(angle), amplitude, margin);
    }

    double squaredHeight(double u, double v) {
        double dx = u - x;
        double dy = v - y;
        double a = dx * cosine + dy * sine;
        double b = dy * cosine - dx * sine;
        double d = a * a * inverseWidth + b * b * inverseHeight;
        // Утверждённая гауссова форма имеет конечную поддержку в эллипсе d < 12.
        if (d < 12) {
            double value = amplitude * Math.exp(-0.5 * d);
            return value * value;
        }
        return 0;
    }
}
