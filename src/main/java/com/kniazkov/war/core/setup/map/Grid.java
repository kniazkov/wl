package com.kniazkov.war.core.setup.map;

import com.kniazkov.war.core.map.Cell;

/**
 * Адресация клеток во всех слоях квадратной карты.
 *
 * @param size число клеток на стороне карты
 */
record Grid(int size) {
    Grid {
        if (size != 64 && size != 128 && size != 256) {
            throw new IllegalArgumentException("Недопустимый размер карты " + size);
        }
    }

    int area() {
        return size * size;
    }

    boolean contains(Cell cell) {
        return cell.x() >= 0 && cell.x() < size && cell.y() >= 0 && cell.y() < size;
    }

    int index(Cell cell) {
        if (!contains(cell)) {
            throw new IndexOutOfBoundsException(cell.toString());
        }
        return cell.y() * size + cell.x();
    }
}
