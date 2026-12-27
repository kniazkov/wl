package com.kniazkov.war.ui.map.vector.hill;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourGrid;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;

/** Один векторный слой светотени версии «Холмы 70%», без изменения мировой географии. */
public final class HillContours {
    /** Число уровней каждого из двух цветов макета. */
    public static final int LEVELS = 11;
    private static final Color SHADOW = new Color(0x083D28);
    private static final Color LIGHT = new Color(0xE7F271);

    private HillContours() {
    }

    /**
     * Рисует затемнения, затем освещённые участки, каждый уровень одной even-odd заливкой.
     * Перо работает в мировых клетках; контуры используют логические пиксели.
     * @param pen установленное перо рабочего блока
     * @param projection подготовленная неизменяемая проекция
     */
    public static void draw(Graphics2D pen, HillProjection projection) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            bands(local, projection, -1);
            bands(local, projection, 1);
        } finally {
            local.dispose();
        }
    }

    private static void bands(Graphics2D pen, HillProjection projection, int direction) {
        pen.setColor(direction < 0 ? SHADOW : LIGHT);
        for (int level = 1; level <= LEVELS; level++) {
            HillProjector.checkpoint();
            drawBand(pen, projection, direction, level);
        }
    }

    private static void drawBand(Graphics2D pen, HillProjection projection, int direction, int level) {
        // Единовременно живёт только один составной путь и его битовый индекс.
        var contour = contour(projection, direction, level);
        if (contour.edges() != 0) {
            pen.setComposite(AlphaComposite.SrcOver.derive(opacity(level)));
            pen.fill(contour.path());
        }
    }

    static Contour.Result contour(HillProjection projection, int direction, int level) {
        return Contour.trace(grid(projection, direction, threshold(level)));
    }

    static ContourGrid grid(HillProjection projection, int direction, double level) {
        return new ContourGrid(region(projection.plan()), projection::shade, direction, level, 0);
    }

    private static ContourRegion region(HillProjectionPlan plan) {
        return new ContourRegion(plan.left(), plan.top(), plan.width(), plan.height());
    }

    static double threshold(int level) {
        return (level - 0.5) / 14;
    }

    static float opacity(int level) {
        // toFixed(4) в макете, затем обычное полупрозрачное SrcOver.
        return (float) (Math.round(10000.0 / (15 - level)) / 10000.0);
    }

    /**
     * Консервативный резерв примитивов одного уровня: Path2D.Float без роста массивов
     * (байт типа и два float на сегмент) и BitSet всех возможных глобальных рёбер.
     * @param plan план проекции рабочего блока
     * @return рабочие байты геометрии сверх резерва самой проекции
     */
    public static long scratchBytes(HillProjectionPlan plan) {
        return Contour.scratchBytes(region(plan));
    }
}
