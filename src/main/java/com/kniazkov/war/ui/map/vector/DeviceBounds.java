package com.kniazkov.war.ui.map.vector;

/**
 * Непустая полуоткрытая область общей растровой сетки мира.
 * @param left первая колонка физических пикселей
 * @param top первая строка физических пикселей
 * @param right исключённая правая граница
 * @param bottom исключённая нижняя граница
 */
public record DeviceBounds(int left, int top, int right, int bottom) {
    /** Проверяет положительные размеры и отсутствие переполнения. */
    public DeviceBounds {
        if (left >= right || top >= bottom || (long) right - left > Integer.MAX_VALUE
                || (long) bottom - top > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Недопустимые границы растра");
        }
    }

    /** {@return ширина в физических пикселях} */
    public int width() {
        return right - left;
    }

    /** {@return высота в физических пикселях} */
    public int height() {
        return bottom - top;
    }

    DeviceBounds padded(int x, int y) {
        return new DeviceBounds(Math.subtractExact(left, x), Math.subtractExact(top, y),
                Math.addExact(right, x), Math.addExact(bottom, y));
    }

    WorldBounds world(RasterScale scale) {
        return new WorldBounds(left / scale.cellWidth(), top / scale.cellHeight(),
                right / scale.cellWidth(), bottom / scale.cellHeight());
    }

    long bytes() {
        return Math.multiplyExact(4L, (long) width() * height());
    }
}
