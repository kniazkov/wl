package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/**
 * Полная консервативная область отдельной осыпи в логических пикселях, включая тень и сглаживание.
 * @param left левая граница включительно
 * @param top верхняя граница включительно
 * @param right правая граница включительно
 * @param bottom нижняя граница включительно
 */
public record MountainScreeFootprint(int left, int top, int right, int bottom) {
    /** Проверяет непустую область. */
    public MountainScreeFootprint {
        if (right < left || bottom < top) {
            throw new IllegalArgumentException("Недопустимая область осыпи");
        }
    }

    /** {@return те же границы в мировых клетках} */
    public WorldBounds worldBounds() {
        double cell = RasterScale.CELL_PIXELS;
        return new WorldBounds(left / cell, top / cell, right / cell, bottom / cell);
    }

    boolean intersects(MountainProjectionPlan area) {
        return left < area.right() && right >= area.left() && top < area.bottom() && bottom >= area.top();
    }

    double radius(int x, int y) {
        return Math.hypot(Math.max((double) x - left, (double) right - x),
                Math.max((double) y - top, (double) bottom - y));
    }
}
