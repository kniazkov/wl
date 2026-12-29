package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;

/** Узел осевой линии в логических пикселях. */
record RiverPoint(double x, double y, double radius) {
    static RiverPoint center(RiverTopology topology, int index, double radius) {
        var cell = topology.cell(index);
        int scale = RasterScale.CELL_PIXELS;
        return new RiverPoint((cell.x() + .5) * scale, (cell.y() + .5) * scale, radius);
    }

    RiverPoint shift(double dx, double dy) {
        return new RiverPoint(x + dx, y + dy, radius);
    }

    RiverPoint midpoint(RiverPoint other, double width) {
        return new RiverPoint((x + other.x) * .5, (y + other.y) * .5, width);
    }
}
