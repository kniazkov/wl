package com.kniazkov.war.ui.map.vector.swamp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ограниченный конфликт соседей; решение не зависит от края или порядка запросов. */
final class SwampTuftSelection {
    private static final int BUCKET = 8;
    private final Map<Long, List<SwampTuft>> grid = new HashMap<>();

    void add(SwampTuft tuft) {
        grid.computeIfAbsent(key(bucket(tuft.x()), bucket(tuft.y())), k -> new ArrayList<>()).add(tuft);
    }

    List<SwampTuft> select(List<SwampTuft> candidates) {
        return candidates.stream().filter(this::wins).sorted(SwampTuft.ORDER).toList();
    }

    private boolean wins(SwampTuft candidate) {
        int x = bucket(candidate.x());
        int y = bucket(candidate.y());
        for (int j = y - 1; j <= y + 1; j++) {
            for (int i = x - 1; i <= x + 1; i++) {
                for (var other : grid.getOrDefault(key(i, j), List.of())) {
                    // Maximal possible radius is 2*1.12*sqrt(8) < 6.34 px.
                    // Даже проигравший более приоритетный кандидат блокирует соседа:
                    // исключаем глобальные цепочки исходного greedy.
                    if (other.priority() < candidate.priority() && other.overlaps(candidate)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static long key(int x, int y) {
        return ((long) y << 32) | Integer.toUnsignedLong(x);
    }

    private static int bucket(double coordinate) {
        return (int) Math.floor(coordinate / BUCKET);
    }
}
