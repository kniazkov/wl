package com.kniazkov.war.ui.map.vector.river;

/** Направленная хорда принятой геометрии: направление выбирается единожды по метрике. */
record RiverStreakChord(int owner, int number, RiverPoint from, RiverPoint to, long start, long end) {
    static RiverStreakChord of(RiverPerspective perspective, int owner, int number) {
        var section = perspective.geometry().section(owner);
        long a = section.endpoint(number, false);
        long b = section.endpoint(number, true);
        float x = perspective.chordTravel(owner, number, false);
        float y = perspective.chordTravel(owner, number, true);
        // В цикле каноническая метрика может встретиться сама с собой.
        // Равные координаты упорядочиваются по мировому ключу, не по направлению потока.
        boolean reverse = x > y || x == y && a > b;
        return new RiverStreakChord(owner, number, section.point(number, reverse),
                section.point(number, !reverse), reverse ? b : a, reverse ? a : b);
    }

    double length() {
        return Math.hypot(to.x() - from.x(), to.y() - from.y());
    }

    RiverStreakPoint at(double distance) {
        double length = length();
        double fraction = length == 0 ? 0 : Math.clamp(distance / length, 0, 1);
        return new RiverStreakPoint(from.x() + fraction * (to.x() - from.x()),
                from.y() + fraction * (to.y() - from.y()),
                from.radius() + fraction * (to.radius() - from.radius()),
                length == 0 ? 1 : (to.x() - from.x()) / length,
                length == 0 ? 0 : (to.y() - from.y()) / length);
    }
}
