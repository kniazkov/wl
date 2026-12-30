package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/** Консервативная быстрая проверка, не влияющая на глобальный порядок художников. */
final class RiverNeighborhood {
    // 4 клетки = 144 px: больше reach продольного следа (96), влияния
    // канала (24), выступа устья и AA. Предикат сухих корней получает
    // тот же запас, включая далеко выступающие кроны.
    private static final int HALO = 4;

    private RiverNeighborhood() {
    }

    static boolean near(RiverTopology topology, WorldBounds area) {
        if (area.empty()) {
            return false;
        }
        int size = topology.geography().size();
        int left = Math.clamp((int) Math.floor(area.left()) - HALO, 0, size - 1);
        int right = Math.clamp((int) Math.ceil(area.right()) + HALO, 1, size);
        int top = Math.clamp((int) Math.floor(area.top()) - HALO, 0, size - 1);
        int bottom = Math.clamp((int) Math.ceil(area.bottom()) + HALO, 1, size);
        for (int y = top; y < bottom; y++) {
            RiverCancellation.check();
            for (int x = left; x < right; x++) {
                if (topology.river(new Cell(x, y))) {
                    return true;
                }
            }
        }
        return false;
    }
}
