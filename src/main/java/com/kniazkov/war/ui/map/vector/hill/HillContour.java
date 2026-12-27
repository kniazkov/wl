package com.kniazkov.war.ui.map.vector.hill;

import java.awt.geom.Path2D;
import java.util.BitSet;

/** Обходит замкнутые кольца неявного графа; каждое пересечение записывается один раз. */
final class HillContour {
    private final HillContourGrid grid;
    private final BitSet visited;
    private final Path2D.Float path;
    private final int edges;
    private int rings;

    HillContour(HillContourGrid grid) {
        this.grid = grid;
        edges = grid.countEdges();
        visited = new BitSet(grid.edgeCapacity());
        // Один MOVE/LINE на ребро и CLOSE на кольцо; кольцо имеет не менее двух рёбер.
        path = new Path2D.Float(Path2D.WIND_EVEN_ODD, capacity(edges));
    }

    static int capacity(int edges) {
        return Math.addExact(edges, edges / 2);
    }

    Result trace() {
        if (edges != 0) {
            for (int y = 0; y < grid.height() - 1; y++) {
                HillProjector.checkpoint();
                for (int x = 0; x < grid.width() - 1; x++) {
                    start(x, y);
                }
            }
        }
        if (visited.cardinality() != edges || rings > edges / 2) {
            throw new IllegalStateException("Неполный или незамкнутый контур холмов");
        }
        return new Result(path, edges, rings);
    }

    private void start(int x, int y) {
        int crossings = grid.crossings(x, y);
        while (crossings != 0) {
            int side = Integer.numberOfTrailingZeros(crossings);
            int edge = grid.edge(x, y, side);
            if (!visited.get(edge)) {
                ring(x, y, side, edge);
            }
            crossings &= crossings - 1;
        }
    }

    private void ring(int x, int y, int side, int first) {
        grid.point(path, first, true);
        visited.set(first);
        int length = 1;
        while (true) {
            if ((length & 255) == 0) {
                HillProjector.checkpoint();
            }
            int next = grid.paired(x, y, side);
            int edge = grid.edge(x, y, next);
            if (edge == first) {
                path.closePath();
                rings++;
                return;
            }
            if (visited.get(edge)) {
                throw new IllegalStateException("Самопересечение графа изолинии");
            }
            grid.point(path, edge, false);
            visited.set(edge);
            length++;
            // Переходим через найденное ребро в соседнюю клетку, где сторона противоположна.
            x += deltaX(next);
            y += deltaY(next);
            side = (next + 2) & 3;
        }
    }

    private static int deltaX(int side) {
        return side == 1 ? 1 : side == 3 ? -1 : 0;
    }

    private static int deltaY(int side) {
        return side == 2 ? 1 : side == 0 ? -1 : 0;
    }

    record Result(Path2D.Float path, int edges, int rings) {
    }
}
