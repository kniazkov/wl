package com.kniazkov.war.ui.map.vector;

/** Разрешение наземной опоры в мировых клетках, независимо от её выступающей фигуры. */
@FunctionalInterface
public interface GroundRoots {
    /** Прежнее поведение без дополнительной границы воды. */
    GroundRoots ALL = (x, y) -> true;

    /**
     * Проверяет координату опоры по графической поверхности, не по правилам движения.
     * @param x мировая абсцисса в клетках
     * @param y мировая ордината в клетках
     * @return сухая опора
     */
    boolean dry(double x, double y);
}
