package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.geom.Path2D;

/** Округлённые относительные команды исходного SVG, с полной выпуклой областью AA. */
final class RiverBankMark {
    private final RiverBankBand band;
    private final boolean curve;
    private final int[] coordinates;

    RiverBankMark(RiverBankBand band, boolean curve, double... points) {
        this.band = band;
        this.curve = curve;
        coordinates = new int[points.length];
        for (int i = 0; i < points.length; i++) {
            coordinates[i] = Math.toIntExact(Math.round(points[i] * 10));
        }
    }

    RiverBankBand band() {
        return band;
    }

    String kind() {
        return curve ? "MqlZ" : band == RiverBankBand.FOAM_NEAR || band == RiverBankBand.FOAM_OUTER ? "MllZ" : "MlZ";
    }

    int[] coordinates() {
        return coordinates.clone();
    }

    void append(Path2D.Float path) {
        int x = coordinates[0];
        int y = coordinates[1];
        path.moveTo(x / 10.0, y / 10.0);
        int start = 2;
        if (curve) {
            path.quadTo((x + coordinates[2]) / 10.0, (y + coordinates[3]) / 10.0,
                    (x + coordinates[4]) / 10.0, (y + coordinates[5]) / 10.0);
            x += coordinates[4];
            y += coordinates[5];
            start = 6;
        }
        for (int i = start; i < coordinates.length; i += 2) {
            x += coordinates[i];
            y += coordinates[i + 1];
            path.lineTo(x / 10.0, y / 10.0);
        }
        path.closePath();
    }

    ShorePlan footprint() {
        var x = extent(0);
        var y = extent(1);
        return new ShorePlan(x.minimum(), y.minimum(), x.maximum(), y.maximum());
    }

    private Extent extent(int axis) {
        int point = coordinates[axis];
        int min = point;
        int max = point;
        for (int i = axis + 2; i < coordinates.length; i += 2) {
            int next = point + coordinates[i];
            min = Math.min(min, next);
            max = Math.max(max, next);
            // Первый относительный член Q — управляющая точка, не начало следующей команды.
            if (!curve || i != axis + 2) {
                point = next;
            }
        }
        return new Extent(Math.floorDiv(min, 10) - 4, Math.floorDiv(max + 9, 10) + 5);
    }

    private record Extent(int minimum, int maximum) {
    }
}
