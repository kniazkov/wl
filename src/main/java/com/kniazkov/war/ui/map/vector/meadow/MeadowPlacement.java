package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;

/** Проверка расположения полного рисунка, отделённая от выбора группы и будущих контуров дорог и воды. */
final class MeadowPlacement {
    // Один физический пиксель при минимальном поддержанном масштабе 25%.
    private static final double CLEARANCE = 4.0 / RasterScale.CELL_PIXELS;

    private MeadowPlacement() {
    }

    static boolean allowed(LandscapeGeometry geometry, WorldBounds bounds) {
        int left = (int) Math.floor(bounds.left() - CLEARANCE);
        int right = (int) Math.floor(bounds.right() + CLEARANCE);
        int top = (int) Math.floor(bounds.top() - CLEARANCE);
        int bottom = (int) Math.floor(bounds.bottom() + CLEARANCE);
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                // Пока не перенесены контуры дорог и берегов, исключаем целиком занятые клетки.
                if (!geometry.meadowCell(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }
}
