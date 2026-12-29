package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.Terrain;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Сохраняет реальные центры, проходы по стороне и соединения с открытой водой. */
final class RiverGuard {
    private static final int TILE = RasterScale.CELL_PIXELS;
    private static final double HALF = TILE / 2.0;
    private static final double RADIUS = 3;
    private static final double DEPTH = 6;

    private RiverGuard() {
    }

    static double distance(RiverTopology graph, Cell cell, double x, double y) {
        var geography = graph.geography();
        if (!geography.contains(cell)) {
            return -RiverProjection.FAR;
        }
        double u = x - (cell.x() + .5) * TILE;
        double v = y - (cell.y() + .5) * TILE;
        if (graph.river(cell)) {
            return river(graph, cell, u, v);
        }
        if (geography.terrain(cell) == Terrain.WATER) {
            return water(graph, cell, u, v);
        }
        return -RiverProjection.FAR;
    }

    private static double river(RiverTopology graph, Cell cell, double u, double v) {
        int index = graph.index(cell);
        double value = RADIUS - Math.hypot(u, v);
        for (int i = 0; i < 4; i++) {
            if (graph.connected(index, i) || graph.mouth(index, i)) {
                value = Math.max(value, segment(i, u, v, 0, HALF));
            }
        }
        return value;
    }

    private static double water(RiverTopology graph, Cell cell, double u, double v) {
        double value = -RiverProjection.FAR;
        for (int i = 0; i < 4; i++) {
            if (graph.river(cell.step(RiverTopology.CARDINAL.get(i)))) {
                value = Math.max(value, segment(i, u, v, HALF - DEPTH, HALF));
            }
        }
        return value;
    }

    static boolean inlet(RiverTopology graph, Cell cell, double x, double y) {
        if (!graph.river(cell)) {
            return false;
        }
        double u = x - (cell.x() + .5) * TILE;
        double v = y - (cell.y() + .5) * TILE;
        int index = graph.index(cell);
        for (int i = 0; i < 4; i++) {
            if (graph.mouth(index, i) && segment(i, u, v, HALF - DEPTH, HALF) > -1.5) {
                return true;
            }
        }
        return false;
    }

    private static double segment(int direction, double u, double v, double first, double last) {
        var d = RiverTopology.CARDINAL.get(direction);
        double along = u * d.dx() + v * d.dy();
        double transverse = u * d.dy() - v * d.dx();
        return RADIUS - Math.hypot(along - Math.clamp(along, first, last), transverse);
    }
}
