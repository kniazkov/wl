package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import java.util.function.BiPredicate;

/** Неизменяемый прямоугольный слой HILLS с продолжением крайней клетки, как в макете. */
final class HillMask {
    private final int width;
    private final int height;
    private final boolean[] hills;

    HillMask(LandscapeGeometry geometry) {
        this(geometry.size(), geometry.size(), (x, y) -> geometry.terrain(new Cell(x, y)) == Terrain.HILLS);
    }

    HillMask(int width, int height, BiPredicate<Integer, Integer> source) {
        if (width < 1 || width > 256 || height < 1 || height > 256) {
            throw new IllegalArgumentException("Недопустимый размер поля холмов");
        }
        this.width = width;
        this.height = height;
        hills = new boolean[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                hills[y * width + x] = source.test(x, y);
            }
        }
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    boolean hill(int x, int y) {
        return hills[Math.clamp(y, 0, height - 1) * width + Math.clamp(x, 0, width - 1)];
    }
}
