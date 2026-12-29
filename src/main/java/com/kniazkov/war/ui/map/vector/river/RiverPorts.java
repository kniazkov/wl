package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.util.ArrayList;
import java.util.List;

/** Общие граничные опоры; ширина и координата вычисляются симметрично с двух сторон. */
final class RiverPorts {
    static final double NARROW = 9;
    static final double WIDE = 23.5;
    private static final double HALF = RasterScale.CELL_PIXELS / 2.0;

    private RiverPorts() {
    }

    static List<RiverPort> collect(RiverTopology graph, int owner) {
        var ports = new ArrayList<RiverPort>(6);
        add(graph, owner, ports);
        int pair = graph.partner(owner);
        if (pair >= 0) {
            add(graph, pair, ports);
        }
        return ports;
    }

    private static void add(RiverTopology graph, int cell, List<RiverPort> ports) {
        int pair = graph.partner(cell);
        for (int d = 0; d < 4; d++) {
            if (graph.mouth(cell, d)) {
                addMouth(graph, cell, pair, d, ports);
            } else if (graph.connected(cell, d) && graph.neighbor(cell, d) != pair) {
                addConnection(graph, cell, pair, d, ports);
            }
        }
    }

    private static void addMouth(RiverTopology graph, int cell, int pair, int direction, List<RiverPort> ports) {
        if (pair >= 0 && graph.mouth(pair, direction)) {
            // Два соседних выхода в WATER образуют один широкий рот.
            // Оба защищённых центровых входа остаются внутри его радиуса.
            if (cell < pair) {
                var a = face(graph, cell, direction, WIDE);
                var b = face(graph, pair, direction, WIDE);
                ports.add(new RiverPort(a.midpoint(b, WIDE), direction, true));
            }
        } else {
            ports.add(new RiverPort(face(graph, cell, direction, NARROW), direction, true));
        }
    }

    private static void addConnection(RiverTopology graph, int cell, int pair, int direction, List<RiverPort> ports) {
        int neighbor = graph.neighbor(cell, direction);
        if (pair >= 0 && graph.connected(pair, direction)
                && graph.partner(neighbor) == graph.neighbor(pair, direction)) {
            // Две параллельные связи — один широкий поперечник, одинаковый
            // для обоих берегов обоих секций. Не добавляем вторую копию.
            if (cell < pair) {
                var a = face(graph, cell, direction, WIDE);
                var b = face(graph, pair, direction, WIDE);
                ports.add(new RiverPort(a.midpoint(b, WIDE), direction, false));
            }
        } else {
            ports.add(new RiverPort(face(graph, cell, direction, NARROW), direction, false));
        }
    }

    private static RiverPoint face(RiverTopology graph, int cell, int direction, double radius) {
        var d = RiverTopology.CARDINAL.get(direction);
        return RiverPoint.center(graph, cell, radius).shift(d.dx() * HALF, d.dy() * HALF);
    }
}
