package com.kniazkov.war.core.map;

import java.util.Collections;
import java.util.Iterator;
import java.util.stream.IntStream;

/**
 * Квадратное кольцо вокруг объекта. Каждый обход вычисляет клетки по запросу.
 *
 * @param map карта, ограничивающая обход
 * @param object объект внутри кольца
 * @param distance расстояние от границы объекта
 */
record CellRing(WorldMap map, MapObject object, int distance) implements Iterable<Cell> {
    CellRing {
        if (distance < 1) {
            throw new IllegalArgumentException("Номер кольца должен быть положительным");
        }
        Cell origin = object.origin();
        int offset = object.type().size() - 1;
        if (!map.contains(origin) || !map.contains(new Cell(origin.x() + offset, origin.y() + offset))) {
            throw new IndexOutOfBoundsException(object.toString());
        }
    }

    @Override
    public Iterator<Cell> iterator() {
        if (distance >= map.size()) {
            return Collections.emptyIterator();
        }
        // Каждая сторона включает свой начальный угол. Конечный угол открывает следующую сторону.
        int span = object.type().size() - 1 + 2 * distance;
        return IntStream.range(0, 4 * span)
                .mapToObj(index -> cellAt(index, span))
                .filter(map::contains)
                .iterator();
    }

    private Cell cellAt(int index, int span) {
        int left = object.origin().x() - distance;
        int top = object.origin().y() - distance;
        int offset = index % span;
        return switch (index / span) {
            case 0 -> new Cell(left, top + offset);
            case 1 -> new Cell(left + offset, top + span);
            case 2 -> new Cell(left + span, top + span - offset);
            case 3 -> new Cell(left + span - offset, top);
            default -> throw new AssertionError(index);
        };
    }
}
