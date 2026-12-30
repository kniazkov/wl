package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.geom.Path2D;

/** Округлённый M и относительные l из исходного SVG, без повторного округления вершин. */
final class SwampMicroMark {
    private final SwampMicroBand band;
    private final int[] coordinates;

    SwampMicroMark(SwampMicroBand band, double... points) {
        this.band = band;
        coordinates = new int[points.length];
        for (int i = 0; i < points.length; i++) {
            coordinates[i] = Math.toIntExact(Math.round(points[i] * 10));
        }
    }

    SwampMicroBand band() {
        return band;
    }

    int[] coordinates() {
        return coordinates.clone();
    }

    void append(Path2D.Float path) {
        int x = coordinates[0];
        int y = coordinates[1];
        path.moveTo(x / 10.0, y / 10.0);
        for (int i = 2; i < coordinates.length; i += 2) {
            x += coordinates[i];
            y += coordinates[i + 1];
            path.lineTo(x / 10.0, y / 10.0);
        }
        path.closePath();
    }
}
