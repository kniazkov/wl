package com.kniazkov.war.ui.map.vector.swamp;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Один составной путь каждого цвета. Пересечения не накапливают непрозрачность. */
final class SwampMicroPaths {
    private final Path2D.Float[] paths = new Path2D.Float[SwampMicroBand.values().length];

    SwampMicroPaths(int owners) {
        // Не более одного четырёхугольника либо треугольника каждого цвета за trial.
        int capacity = 5 * owners * SwampMicroGenerator.TRIALS;
        for (int i = 0; i < paths.length; i++) {
            paths[i] = new Path2D.Float(Path2D.WIND_NON_ZERO, capacity);
        }
    }

    void add(SwampMicroMark mark) {
        mark.append(paths[mark.band().ordinal()]);
    }

    void paint(Graphics2D pen, SwampMicroBand band) {
        SwampNeighborhood.checkpoint();
        pen.setColor(band.color());
        pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
        pen.fill(paths[band.ordinal()]);
    }

    static long bytes(int owners) {
        // 5 типов и 10 float на один замкнутый четырёхугольник,
        // консервативно по одному на каждый цвет всех 210 испытаний.
        return 45L * owners * SwampMicroGenerator.TRIALS * SwampMicroBand.values().length;
    }
}
