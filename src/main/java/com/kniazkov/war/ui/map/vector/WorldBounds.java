package com.kniazkov.war.ui.map.vector;

/**
 * Полуоткрытая область рисунка в единицах клетки (не пикселях экрана).
 * @param left левая граница
 * @param top верхняя граница
 * @param right правая граница
 * @param bottom нижняя граница
 */
public record WorldBounds(double left, double top, double right, double bottom) {
    /** Проверяет конечность и порядок границ, пустая область допустима при запросе. */
    public WorldBounds {
        if (!Double.isFinite(left) || !Double.isFinite(top) || !Double.isFinite(right)
                || !Double.isFinite(bottom) || left > right || top > bottom) {
            throw new IllegalArgumentException("Недопустимые границы рисунка");
        }
    }

    /** {@return отсутствие площади} */
    public boolean empty() {
        return left == right || top == bottom;
    }

    /**
     * Сравнивает полные области; касание полуоткрытых границ не образует общей площади.
     * @param other другая область
     * @return имеет ли пересечение положительную площадь
     */
    public boolean intersects(WorldBounds other) {
        return !empty() && !other.empty() && left < other.right && right > other.left
                && top < other.bottom && bottom > other.top;
    }
}
