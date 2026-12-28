package com.kniazkov.war.ui.map.vector.water;

/** Внутренний исходный прямоугольник с запасом в пределах истинной глобальной сетки. */
record ShoreWindow(int left, int top, int right, int bottom) {
    static ShoreWindow of(ShorePlan plan, ShoreSource source) {
        return of(plan, source, ShoreSource.GUARD);
    }

    static ShoreWindow of(ShorePlan plan, ShoreSource source, int guard) {
        int halo = ShorePlan.BLUR_HALO;
        return new ShoreWindow(source.x(source.x(plan.left(), guard) - halo),
                source.y(source.y(plan.top(), guard) - halo),
                source.x(source.x(plan.right() - 1, guard) + halo) + 1,
                source.y(source.y(plan.bottom() - 1, guard) + halo) + 1);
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
