package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.RasterScale;

/** Сопрягает только материал в последних 12 пикселях настоящего устья. */
final class RiverMouthBlend {
    private static final int TILE = RasterScale.CELL_PIXELS;
    private static final double HALF = TILE / 2.0;
    private static final double FADE = 12;
    private static final int GUARD = 4;

    private RiverMouthBlend() {
    }

    static RiverMaterialPoint point(RiverTopology graph, RiverFieldPoint field, float sea, int x, int y) {
        double fraction = fraction(graph, x, y);
        if (fraction == 0) {
            return new RiverMaterialPoint((double) x + GUARD, (double) y + GUARD, field);
        }
        // Поле #324 защищает географию, временно ограничивая open в RIVER.
        // Для материала мягко возвращаем фактическую морскую составляющую
        // у общего выхода, не изменяя ни одного знака исходного поля.
        double distance = field.distance() + fraction * Math.max(0, (double) sea - field.distance());
        double inland = field.inland() + fraction
                * (RiverFieldMath.blend(field.protectedChannel(), sea).inland() - field.inland());
        return new RiverMaterialPoint((double) x + GUARD, (double) y + GUARD, field, distance, inland);
    }

    static double fraction(RiverTopology graph, int x, int y) {
        var cell = new Cell(Math.floorDiv(x, TILE), Math.floorDiv(y, TILE));
        if (!graph.river(cell)) {
            return 0;
        }
        double u = x - (cell.x() + .5) * TILE;
        double v = y - (cell.y() + .5) * TILE;
        int index = graph.index(cell);
        double weight = 0;
        for (int i = 0; i < 4; i++) {
            if (graph.mouth(index, i)) {
                var d = RiverTopology.CARDINAL.get(i);
                double along = u * d.dx() + v * d.dy();
                double t = Math.clamp((along - HALF + FADE) / FADE, 0, 1);
                weight = Math.max(weight, t * t * (3 - 2 * t));
            }
        }
        return weight;
    }
}
