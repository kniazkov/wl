package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;

/** Четыре стороны клетки. Обход направлен так, что открытая вода всегда справа от ребра. */
public enum WaterSide {
    /** Верхняя сторона, слева направо. */
    NORTH(Direction.NORTH, 0, 0, 1, 0),
    /** Правая сторона, сверху вниз. */
    EAST(Direction.EAST, 1, 0, 1, 1),
    /** Нижняя сторона, справа налево. */
    SOUTH(Direction.SOUTH, 1, 1, 0, 1),
    /** Левая сторона, снизу вверх. */
    WEST(Direction.WEST, 0, 1, 0, 0);

    private static final WaterSide[] SIDES = values();
    private final Direction outward;
    private final int startX;
    private final int startY;
    private final int endX;
    private final int endY;

    WaterSide(Direction outward, int startX, int startY, int endX, int endY) {
        this.outward = outward;
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
    }

    static WaterSide at(int id) {
        return SIDES[id];
    }

    /** {@return направление от открытой воды к соседней клетке} */
    public Direction outward() {
        return outward;
    }

    /**
     * Первая вершина ориентированного ребра.
     * @param owner клетка открытой воды
     * @return координаты вершины, в клеточных единицах
     */
    public Cell from(Cell owner) {
        return new Cell(owner.x() + startX, owner.y() + startY);
    }

    /**
     * Последняя вершина ориентированного ребра.
     * @param owner клетка открытой воды
     * @return координаты вершины
     */
    public Cell to(Cell owner) {
        return new Cell(owner.x() + endX, owner.y() + endY);
    }

    Cell ownerAt(Cell start) {
        return new Cell(start.x() - startX, start.y() - startY);
    }
}
