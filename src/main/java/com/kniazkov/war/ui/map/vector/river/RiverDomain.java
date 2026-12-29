package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Ограничение русла реальной географией с сухим краем и диагональным перешейком. */
final class RiverDomain {
    private static final double BANK = 3;

    private RiverDomain() {
    }

    static double boundary(LandscapeGeometry geography, int col, int row, double x, double y) {
        var cell = new Cell(col, row);
        boolean wet = water(geography, cell);
        double nearest = RiverProjection.FAR;
        // Радиус примитива меньше клетки; двух рядов достаточно даже для
        // фоновой отрицательной полосы. Диагональная суша учитывается тоже.
        for (int j = row - 2; j <= row + 2; j++) {
            for (int i = col - 2; i <= col + 2; i++) {
                var candidate = new Cell(i, j);
                if (water(geography, candidate) != wet) {
                    nearest = Math.min(nearest, distance(i, j, x, y));
                }
            }
        }
        return (wet ? nearest : -nearest) - BANK;
    }

    private static boolean water(LandscapeGeometry geography, Cell cell) {
        return geography.contains(cell) && geography.terrain(cell).water();
    }

    private static double distance(int col, int row, double x, double y) {
        int scale = RasterScale.CELL_PIXELS;
        double dx = Math.max(0, Math.abs(x - (col + .5) * scale) - scale * .5);
        double dy = Math.max(0, Math.abs(y - (row + .5) * scale) - scale * .5);
        return Math.hypot(dx, dy);
    }
}
