package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Стабильный кандидат центра группы, из которого соседние кандидаты выбирают независимый приоритет. */
record MeadowCenter(Cell owner, double x, double y, long priority) {
    // При локальном исключении получаем около 0.54 группы на клетку (86 на 160 в макете).
    private static final double DENSITY = 0.65;
    private static final double DISTANCE = 22.0 / RasterScale.CELL_PIXELS;

    static MeadowCenter at(LandscapeGeometry geometry, Cell owner) {
        if (!geometry.meadowCell(owner.x(), owner.y())) {
            return null;
        }
        var random = new MeadowRandom(geometry.variation(owner, FigureLayer.MEADOW, 0, 0));
        if (random.next() >= DENSITY) {
            return null;
        }
        return new MeadowCenter(owner, owner.x() + random.next(), owner.y() + random.next(),
                geometry.variation(owner, FigureLayer.MEADOW, 0, 1));
    }

    boolean selected(LandscapeGeometry geometry) {
        // Минимум локальных приоритетов: два центра ближе 22 px не могут победить одновременно.
        for (int row = owner.y() - 1; row <= owner.y() + 1; row++) {
            for (int column = owner.x() - 1; column <= owner.x() + 1; column++) {
                if (column != owner.x() || row != owner.y()) {
                    var other = at(geometry, new Cell(column, row));
                    if (other != null && preferred(other)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean preferred(MeadowCenter other) {
        double dx = x - other.x;
        double dy = y - other.y;
        if (dx * dx + dy * dy >= DISTANCE * DISTANCE) {
            return false;
        }
        int order = Long.compareUnsigned(other.priority, priority);
        return order < 0 || order == 0 && Cell.ROW_ORDER.compare(other.owner, owner) < 0;
    }
}
