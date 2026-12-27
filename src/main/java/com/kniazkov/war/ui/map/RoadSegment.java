package com.kniazkov.war.ui.map;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Direction;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.ui.map.vector.RoadLine;
import java.util.ArrayList;
import java.util.List;

/**
 * Отрезок для рисования дороги между центрами клеток. Не задаёт правила движения.
 * @param from начало отрезка
 * @param to конец отрезка, совпадает с началом для одиночной клетки
 */
public record RoadSegment(Cell from, Cell to) implements RoadLine {
    /**
     * Собирает линии без повторов. Одну и ту же географию достаточно обработать один раз.
     * @param map неизменяемая карта
     * @return отрезки в порядке обхода по строкам
     */
    public static List<RoadSegment> on(WorldMap map) {
        var segments = new ArrayList<RoadSegment>();
        for (int y = 0; y < map.size(); y++) {
            for (int x = 0; x < map.size(); x++) {
                var cell = new Cell(x, y);
                if (map.hasRoad(cell)) {
                    append(map, cell, segments);
                }
            }
        }
        return List.copyOf(segments);
    }

    private static void append(WorldMap map, Cell cell, List<RoadSegment> segments) {
        boolean alone = true;
        for (var direction : Direction.values()) {
            var next = cell.step(direction);
            if (map.contains(next) && map.hasRoad(next)) {
                alone = false;
                if (Cell.ROW_ORDER.compare(cell, next) < 0 && visible(map, cell, next)) {
                    segments.add(new RoadSegment(cell, next));
                }
            }
        }
        if (alone) {
            segments.add(new RoadSegment(cell, cell));
        }
    }

    private static boolean visible(WorldMap map, Cell a, Cell b) {
        if (a.x() != b.x() && a.y() != b.y()) {
            // У поворота или развилки не срезаем угол. В полном квадрате оставляем две диагонали.
            return map.hasRoad(new Cell(a.x(), b.y())) == map.hasRoad(new Cell(b.x(), a.y()));
        }
        // Если четыре ветви сходятся между клетками, рисуем пересечение без рамки вокруг него.
        int dx = b.y() - a.y();
        int dy = b.x() - a.x();
        return !parallel(map, a, b, dx, dy) && !parallel(map, a, b, -dx, -dy);
    }

    private static boolean parallel(WorldMap map, Cell a, Cell b, int dx, int dy) {
        var side = new Cell(a.x() + dx, a.y() + dy);
        return map.contains(side) && map.hasRoad(side) && map.hasRoad(new Cell(b.x() + dx, b.y() + dy));
    }
}
