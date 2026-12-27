package com.kniazkov.war.ui.map.vector.mountain;

/**
 * Одна конечная ломаная составляющая скалы в логических пикселях.
 * @param x абсцисса центра
 * @param y ордината центра
 * @param height высота до добавления фактуры
 * @param radius масштаб ломаных граней
 * @param angle поворот относительно мировой оси
 */
public record MountainCone(double x, double y, double height, double radius, double angle) {
    /** Наибольшая высота: 29+14+4*3.4+12; отроги и седловины не выше вершины. */
    public static final double MAX_HEIGHT = 68.6;
    /** Наибольший радиус: 23+5.5+4*1.7+2. */
    public static final double MAX_RADIUS = 37.3;
    /** Наибольший запас конечной поддержки по каждой оси. */
    public static final double MAX_SUPPORT = 1.4 * MAX_RADIUS;

    /** Проверяет конечность и общие пределы параметров макета. */
    public MountainCone {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(angle)
                || !(height > 0 && height <= MAX_HEIGHT) || !(radius > 0 && radius <= MAX_RADIUS)) {
            throw new IllegalArgumentException("Недопустимые параметры скалы");
        }
    }

    /**
     * {@return верхняя граница поддержки по каждой оси в логических пикселях}
     * В формуле ломаной грани обе нормы не меньше евклидовой, поэтому
     * запас 1.4r из исходного cone() заведомо покрывает ненулевую область.
     */
    public double support() {
        return 1.4 * radius;
    }
}
