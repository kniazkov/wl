package com.kniazkov.war.rules.movement;

import java.util.Arrays;

/** Четыре временных массива одного равномерного запроса; доступ имеет только владелец аренды. */
record UniformWorkspace(UniformRouteSearch.Node[] best, int[] costs, byte[] benefits, byte[] overlaps) {
    UniformWorkspace(int count) {
        this(new UniformRouteSearch.Node[count], new int[count], new byte[count], new byte[count]);
    }

    void reset() {
        // Метки содержат цепочки предков. Не оставляем даже недостроенный маршрут.
        Arrays.fill(best, null);
        Arrays.fill(costs, 0);
        Arrays.fill(benefits, (byte) 0);
        Arrays.fill(overlaps, (byte) 0);
    }
}
