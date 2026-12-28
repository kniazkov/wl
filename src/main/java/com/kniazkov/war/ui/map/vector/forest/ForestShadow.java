package com.kniazkov.war.ui.map.vector.forest;

/**
 * Эллипс утверждённой мягкой тени дерева в мировых клетках.
 * @param x центр по абсциссе
 * @param y центр по ординате
 * @param rx горизонтальный радиус
 * @param ry вертикальный радиус
 */
public record ForestShadow(double x, double y, double rx, double ry) {
}
