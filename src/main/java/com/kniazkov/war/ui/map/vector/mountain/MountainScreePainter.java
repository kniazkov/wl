package com.kniazkov.war.ui.map.vector.mountain;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Три исходные грани; один переиспользуемый путь на независимый проход растеризации. */
final class MountainScreePainter {
    private static final Color SHADOW = new Color(0x384437);
    private static final Color LIGHT = new Color(0x8d897a);
    private static final Color DARK = new Color(0x62655b);
    private static final Color HIGHLIGHT = new Color(0xc4bba4);
    private static final AlphaComposite SHADE = AlphaComposite.SrcOver.derive(.68f);
    // Четыре вершины и CLOSE. Запас на пять типов и десять double
    // исключает расширение массива даже при полном первом фрагменте.
    static final long PATH_BYTES = 5L + 10L * Double.BYTES;
    private final Path2D.Double path = new Path2D.Double(Path2D.WIND_NON_ZERO, 5);
    private final Graphics2D pen;

    MountainScreePainter(Graphics2D pen) {
        this.pen = pen;
    }

    void draw(MountainScreeFragment fragment) {
        path.reset();
        move(fragment, -1, 0);
        line(fragment, .7, .52);
        line(fragment, 1.44, .22);
        line(fragment, -.28, -.95);
        fill(SHADOW, SHADE);
        path.reset();
        move(fragment, -1, 0);
        line(fragment, -.28, -.95);
        line(fragment, 1, -.12);
        line(fragment, .35, .23);
        fill(fragment.light() ? LIGHT : DARK, AlphaComposite.SrcOver);
        path.reset();
        move(fragment, -1, 0);
        line(fragment, -.28, -.95);
        line(fragment, 0, -.4);
        fill(HIGHLIGHT, AlphaComposite.SrcOver);
    }

    private void move(MountainScreeFragment fragment, double dx, double dy) {
        path.moveTo(fragment.coordinate(fragment.x(), dx), fragment.coordinate(fragment.y(), dy));
    }

    private void line(MountainScreeFragment fragment, double dx, double dy) {
        path.lineTo(fragment.coordinate(fragment.x(), dx), fragment.coordinate(fragment.y(), dy));
    }

    private void fill(Color color, AlphaComposite alpha) {
        path.closePath();
        pen.setComposite(alpha);
        pen.setColor(color);
        pen.fill(path);
    }
}
