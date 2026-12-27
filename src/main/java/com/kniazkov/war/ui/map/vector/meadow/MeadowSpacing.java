package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import java.util.Arrays;
import java.util.List;

/** Временный примитивный индекс уже принятых членов групп; не остаётся в сцене. */
final class MeadowSpacing {
    private static final double MIN_SQUARED = 10.0 / (RasterScale.CELL_PIXELS * RasterScale.CELL_PIXELS);
    private static final int MAX_PER_OWNER = 11;
    private final int size;
    private final int[] heads;
    private final int[] next;
    private final List<VectorFigure> figures;

    MeadowSpacing(int size, List<VectorFigure> figures) {
        this.size = size;
        this.figures = figures;
        heads = new int[size * size];
        Arrays.fill(heads, -1);
        // Один halo и не более десяти членов для каждого потенциального владельца.
        next = new int[Math.multiplyExact(heads.length, MAX_PER_OWNER)];
    }

    boolean clear(double x, double y) {
        int cx = (int) Math.floor(x);
        int cy = (int) Math.floor(y);
        for (int row = Math.max(0, cy - 1); row <= Math.min(size - 1, cy + 1); row++) {
            for (int column = Math.max(0, cx - 1); column <= Math.min(size - 1, cx + 1); column++) {
                if (near(heads[row * size + column], x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean near(int index, double x, double y) {
        for (int i = index; i >= 0; i = next[i]) {
            var figure = figures.get(i);
            double dx = figure.x() - x;
            double dy = figure.y() - y;
            if (dx * dx + dy * dy < MIN_SQUARED) {
                return true;
            }
        }
        return false;
    }

    void add(VectorFigure figure) {
        int index = figures.size();
        int cell = (int) Math.floor(figure.y()) * size + (int) Math.floor(figure.x());
        next[index] = heads[cell];
        heads[cell] = index;
        figures.add(figure);
    }
}
