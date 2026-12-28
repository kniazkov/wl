package com.kniazkov.war.ui.map.vector.water;

/** Внутренний исходный прямоугольник с запасом в пределах истинной глобальной сетки. */
record ShoreWindow(int left, int top, int right, int bottom) {
    static ShoreWindow of(ShorePlan plan, ShoreSource source) {
        int halo = ShorePlan.BLUR_HALO;
        return new ShoreWindow(source.x(source.x(plan.left()) - halo), source.y(source.y(plan.top()) - halo),
                source.x(source.x(plan.right() - 1) + halo) + 1,
                source.y(source.y(plan.bottom() - 1) + halo) + 1);
    }

    int width() {
        return right - left;
    }

    int height() {
        return bottom - top;
    }

    int index(int x, int y) {
        return (y - top) * width() + x - left;
    }
}
