package com.kniazkov.war.ui.map.vector.contour;

import java.awt.geom.Path2D;
import java.util.BitSet;
import java.util.concurrent.CancellationException;

/** Обходит замкнутые кольца неявного графа; каждое пересечение записывается один раз. */
public final class Contour {
    private final ContourGrid grid;
    private final BitSet visited;
    private final Path2D.Float path;
    private final int edges;
    private int rings;

    private Contour(ContourGrid grid) {
        this.grid = grid;
        edges = grid.countEdges();
        visited = new BitSet(grid.edgeCapacity());
        // Один MOVE/LINE на ребро и CLOSE на кольцо; кольцо имеет не менее двух рёбер.
        path = new Path2D.Float(Path2D.WIND_EVEN_ODD, capacity(edges));
    }

    /**
     * Верх числа сегментов: одно MOVE/LINE на пересечение и CLOSE на кольцо.
     * @param edges число пересечённых рёбер
     * @return ёмкость пути
     */
    public static int capacity(int edges) {
        if (edges < 0) {
            throw new IllegalArgumentException("Отрицательное число рёбер");
        }
        return Math.addExact(edges, edges / 2);
    }

    /**
     * Обходит кольца одной изолинии в каноническом мировом порядке.
     * @param grid неявный граф пересечений
     * @return самостоятельный путь и числа рёбер/колец
     */
    public static Result trace(ContourGrid grid) {
        checkpoint();
        return new Contour(grid).trace();
    }

    /**
     * Консервативный резерв одного уровня: Path2D.Float и битовый индекс,
     * без скалярного поля. Все массивы имеют окончательную ёмкость до обхода.
     * @param region рабочая область
     * @return рабочие байты двух массивов пути и BitSet
     */
    public static long scratchBytes(ContourRegion region) {
        long nodes = (long) region.width() * region.height();
        long edges = 2 * nodes - region.width() - region.height();
        int capacity = capacity(Math.toIntExact(edges));
        long visited = 8 * ((2 * nodes + 63) / 64);
        return Math.addExact(9L * capacity, visited);
    }

    static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Построение изолинии отменено");
        }
    }

    private Result trace() {
        if (edges != 0) {
            for (int y = 0; y < grid.height() - 1; y++) {
                checkpoint();
                for (int x = 0; x < grid.width() - 1; x++) {
                    start(x, y);
                }
            }
        }
        if (visited.cardinality() != edges || rings > edges / 2) {
            throw new IllegalStateException("Неполный или незамкнутый контур");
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
                checkpoint();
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

    /**
     * Результат одного обхода; путь передан во владение вызывающему коду,
     * не разделяется между уровнями или работниками.
     * @param path составной контур even-odd
     * @param edges число пересечённых рёбер
     * @param rings число замкнутых колец
     */
    public record Result(Path2D.Float path, int edges, int rings) {
    }
}
