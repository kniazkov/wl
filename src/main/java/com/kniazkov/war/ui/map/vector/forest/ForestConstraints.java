package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;

/** Проверяет полное наземное основание по исходным клеткам и площадкам. */
final class ForestConstraints {
    private final LandscapeGeometry geometry;

    ForestConstraints(LandscapeGeometry geometry) {
        this.geometry = geometry;
    }

    boolean forest(int x, int y) {
        return terrain(x, y, Terrain.FOREST);
    }

    boolean isolated(Cell owner) {
        int x = owner.x();
        int y = owner.y();
        return !forest(x - 1, y) && !forest(x + 1, y) && !forest(x, y - 1) && !forest(x, y + 1);
    }

    boolean basin(Cell owner) {
        int count = 0;
        for (int y = owner.y() - 1; y <= owner.y() + 1; y++) {
            for (int x = owner.x() - 1; x <= owner.x() + 1; x++) {
                if (terrain(x, y, Terrain.MOUNTAINS)) {
                    count++;
                }
            }
        }
        // Исходный особый компактный образец применяется в окружении
        // реальных скал, а не в фиксированной точке конкретного макета.
        return count >= 2;
    }

    boolean allowed(ForestCandidate point, Cell owner) {
        if (!point.owner().equals(owner) || !forest(owner.x(), owner.y())) {
            return false;
        }
        var b = ForestFootprint.base(point.x(), point.y(), point.scale());
        for (int y = (int) Math.floor(b.top()); y < (int) Math.ceil(b.bottom()); y++) {
            for (int x = (int) Math.floor(b.left()); x < (int) Math.ceil(b.right()); x++) {
                var cell = new Cell(x, y);
                if (!forest(x, y) || geometry.hasBridge(cell) || geometry.objectAt(cell).isPresent()) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean terrain(int x, int y, Terrain expected) {
        var cell = new Cell(x, y);
        return geometry.contains(cell) && geometry.terrain(cell) == expected;
    }
}
