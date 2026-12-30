package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.util.Optional;

/** Консервативная быстрая проверка, не влияющая на глобальный порядок художников. */
final class RiverNeighborhood {
    // 4 клетки = 144 px: больше reach продольного следа (96), влияния
    // канала (24), выступа устья и AA. Предикат сухих корней получает
    // тот же запас, включая далеко выступающие кроны.
    private static final int HALO = 4;

    // Полная клетка владельца плюс две клетки: 72 px. Вне этого
    // охвата отсутствует влияние материала (-24 px от канала), а
    // полный охват сухих деталей не может касаться настоящей реки.
    private static final int SUPPORT = 2;

    private RiverNeighborhood() {
    }

    static Optional<WorldBounds> support(RiverTopology topology, WorldBounds area) {
        if (area.empty()) {
            return Optional.empty();
        }
        int size = topology.geography().size();
        int left = Math.max(0, (int) Math.floor(area.left()) - HALO);
        int right = Math.min(size, (int) Math.ceil(area.right()) + HALO);
        int top = Math.max(0, (int) Math.floor(area.top()) - HALO);
        int bottom = Math.min(size, (int) Math.ceil(area.bottom()) + HALO);
        int minX = size;
        int minY = size;
        int maxX = -1;
        int maxY = -1;
        for (int y = top; y < bottom; y++) {
            RiverCancellation.check();
            for (int x = left; x < right; x++) {
                if (topology.river(new Cell(x, y))) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        double x1 = Math.max(area.left(), minX - SUPPORT);
        double y1 = Math.max(area.top(), minY - SUPPORT);
        double x2 = Math.min(area.right(), maxX + 1 + SUPPORT);
        double y2 = Math.min(area.bottom(), maxY + 1 + SUPPORT);
        return maxX < 0 || x1 >= x2 || y1 >= y2 ? Optional.empty()
                : Optional.of(new WorldBounds(x1, y1, x2, y2));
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
