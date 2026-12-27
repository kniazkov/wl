package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Глобальная исходная сетка макета, единственная граница интерполяции для всех блоков. */
record MountainDomain(int width, int height) {
    static final int OFFSET = 4;
    private static final int CELL = RasterScale.CELL_PIXELS;

    MountainDomain {
        if (width < 1 || width > 256 || height < 1 || height > 256) {
            throw new IllegalArgumentException("Недопустимый размер мира гор");
        }
    }

    int left() {
        return -OFFSET;
    }

    int top() {
        return -OFFSET;
    }

    int columns() {
        return width * CELL + 2 * OFFSET + 1;
    }

    int rows() {
        // В original mountainRange L=H+64: исходные склоны перед экранной нижней границей.
        return screenRows() + 64;
    }

    int screenRows() {
        return height * CELL + 2 * OFFSET + 1;
    }

    int right() {
        return left() + columns();
    }

    int bottom() {
        return top() + rows();
    }

    boolean interior(int x, int y) {
        return x > left() && x < right() - 1 && y > top() && y < bottom() - 1;
    }
}
