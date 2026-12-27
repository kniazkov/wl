package com.kniazkov.war.ui.map;

import com.kniazkov.war.ui.map.vector.BlockPosition;
import com.kniazkov.war.ui.map.vector.BlockRasterizer;
import com.kniazkov.war.ui.map.vector.RasterDemand;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Спрос видимой части общей физической сетки и первого кольца соседей. */
final class VisibleBlocks {
    private static final int CELLS = BlockRasterizer.BLOCK_CELLS;

    private VisibleBlocks() {
    }

    static RasterDemand demand(int size, Graphics2D pen, Rectangle visible, RasterScale scale) {
        var transform = pen.getTransform();
        var clip = pen.getClip();
        // Camera.visible() уже содержит запас; точный clip кадра при наличии имеет приоритет.
        var shape = clip == null ? new Rectangle2D.Double((double) visible.x * Camera.TILE,
                (double) visible.y * Camera.TILE, (double) visible.width * Camera.TILE,
                (double) visible.height * Camera.TILE) : clip;
        var area = transform.createTransformedShape(shape).getBounds2D();
        double left = Math.round(transform.getTranslateX());
        double top = Math.round(transform.getTranslateY());
        int count = (size + CELLS - 1) / CELLS;
        var blocks = new ArrayList<BlockPosition>();
        for (int row = 0; row < count; row++) {
            for (int column = 0; column < count; column++) {
                var position = new BlockPosition(column, row);
                if (intersects(area, position, size, scale, left, top)) {
                    blocks.add(position);
                }
            }
        }
        return new RasterDemand(blocks, neighbors(count, blocks));
    }

    private static boolean intersects(Rectangle2D area, BlockPosition position, int size,
                                      RasterScale scale, double left, double top) {
        int x = position.column() * CELLS;
        int y = position.row() * CELLS;
        int x0 = scale.edgeX(x);
        int y0 = scale.edgeY(y);
        int x1 = scale.edgeX(Math.min(size, x + CELLS));
        int y1 = scale.edgeY(Math.min(size, y + CELLS));
        return area.intersects(left + x0, top + y0, x1 - x0, y1 - y0);
    }

    private static List<BlockPosition> neighbors(int count, List<BlockPosition> visible) {
        var around = new ArrayList<BlockPosition>();
        if (visible.isEmpty()) {
            return around;
        }
        // Пересечение осевой сетки с прямоугольником clip даёт непрерывный прямоугольник блоков.
        var first = visible.getFirst();
        var last = visible.getLast();
        for (int row = Math.max(0, first.row() - 1); row <= Math.min(count - 1, last.row() + 1); row++) {
            for (int column = Math.max(0, first.column() - 1);
                 column <= Math.min(count - 1, last.column() + 1); column++) {
                if (column < first.column() || column > last.column() || row < first.row() || row > last.row()) {
                    around.add(new BlockPosition(column, row));
                }
            }
        }
        around.sort(Comparator.comparingInt(position -> distance(position, first, last)));
        return around;
    }

    private static int distance(BlockPosition position, BlockPosition first, BlockPosition last) {
        return Math.max(0, Math.max(first.column() - position.column(), position.column() - last.column()))
                + Math.max(0, Math.max(first.row() - position.row(), position.row() - last.row()));
    }
}
