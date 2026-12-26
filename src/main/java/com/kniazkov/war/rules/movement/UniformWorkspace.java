package com.kniazkov.war.rules.movement;

import java.util.Arrays;

/** Временные массивы одного равномерного запроса; доступ имеет только владелец аренды. */
// Массивы не являются опубликованными данными: их получает только эксклюзивный владелец набора.
@SuppressWarnings("PMD.MethodReturnsInternalArray")
final class UniformWorkspace {
    private final UniformRouteSearch.Node[] best;
    private final int[] costs;
    private final byte[] benefits;
    private final byte[] overlaps;
    private final int arenaLimit;
    private UniformArena arena;

    UniformWorkspace(int count) {
        this(count, UniformArena.LIMIT);
    }

    UniformWorkspace(int count, int arenaLimit) {
        best = new UniformRouteSearch.Node[count];
        costs = new int[count];
        benefits = new byte[count];
        overlaps = new byte[count];
        this.arenaLimit = arenaLimit;
    }

    UniformRouteSearch.Node[] best() {
        return best;
    }

    int[] costs() {
        return costs;
    }

    byte[] benefits() {
        return benefits;
    }

    byte[] overlaps() {
        return overlaps;
    }

    UniformArena arena() {
        // Арена выделяется только у занятого рабочего набора большой карты, один раз.
        if (arena == null) {
            arena = new UniformArena(costs.length, arenaLimit);
        }
        return arena;
    }

    void reset() {
        // Метки содержат цепочки предков. Не оставляем даже недостроенный маршрут.
        Arrays.fill(best, null);
        Arrays.fill(costs, 0);
        Arrays.fill(benefits, (byte) 0);
        Arrays.fill(overlaps, (byte) 0);
        if (arena != null) {
            arena.reset();
        }
    }
}
