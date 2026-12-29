package com.kniazkov.war.ui.map.vector.river;

/** Дискретная ось исходного макета либо принятого мирового графа. */
interface RiverStreakCourse {
    int size();

    Walk start(int index);

    @FunctionalInterface
    interface Walk {
        RiverStreakPoint at(int steps);
    }
}
