package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Локальные корзины оснований. Максимум расстояния всегда меньше стороны клетки. */
final class ForestBins {
    private static final double SPACING = 4.6 / RasterScale.CELL_PIXELS;
    private final int size;
    private final List<List<VectorFigure>> cells;

    ForestBins(int size) {
        this.size = size;
        cells = new ArrayList<>(Collections.nCopies(size * size, null));
    }

    void add(VectorFigure figure) {
        int index = figure.owner().y() * size + figure.owner().x();
        var list = cells.get(index);
        if (list == null) {
            list = new ArrayList<>();
            cells.set(index, list);
        }
        list.add(figure);
    }

    boolean fits(ForestCandidate point, boolean sapling) {
        var owner = point.owner();
        for (int y = Math.max(0, owner.y() - 1); y < Math.min(size, owner.y() + 2); y++) {
            for (int x = Math.max(0, owner.x() - 1); x < Math.min(size, owner.x() + 2); x++) {
                if (!fits(point, sapling, y * size + x)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean fits(ForestCandidate point, boolean sapling, int index) {
        var list = cells.get(index);
        if (list != null) {
            for (var other : list) {
                double dx = point.x() - other.x();
                double dy = (point.y() - other.y()) * 1.22;
                double distance = dx * dx + dy * dy;
                double radius = SPACING * (point.scale() + other.scale());
                // Саженец намеренно растёт рядом с основным деревом, как в
                // woodland(). Однако никакие основания не могут совпадать.
                if (distance == 0 || !sapling && !ForestFootprint.sapling(other) && distance < radius * radius) {
                    return false;
                }
            }
        }
        return true;
    }
}
