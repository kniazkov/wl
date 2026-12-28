package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.RasterScratch;
import com.kniazkov.war.ui.map.vector.VectorFigure;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.util.List;

/** Ограниченный художник леса: все тени, затем все кроны в едином порядке глубины. */
public final class ForestPainter {
    private ForestPainter() {
    }

    /**
     * Рисует полные фигуры, полученные из пространственного индекса в глобальном порядке.
     * Не режет кроны или тени по клетке-владельцу. Состояние пера сохраняется;
     * игровая геометрия и другие слои не изменяются.
     * @param pen перо рабочего блока в мировых клетках
     * @param area рабочая область блока с запасом
     * @param figures выборка VectorScene.query в глобальном порядке без дублей
     */
    public static void draw(Graphics2D pen, WorldBounds area, List<VectorFigure> figures) {
        if (figures.stream().noneMatch(f -> f.layer() == FigureLayer.FOREST)) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            var scratch = new RasterScratch(local.getTransform(), area);
            shadows(local, figures, scratch);
            trees(local, area, figures, scratch);
        } finally {
            local.dispose();
        }
    }

    private static void shadows(Graphics2D pen, List<VectorFigure> figures, RasterScratch scratch) {
        // Дочернее перо удерживает последний PaintContext лишь до выхода из
        // фазы теней; затем тот же массив становится представлением заливки.
        var local = (Graphics2D) pen.create();
        try {
            var ellipse = new Ellipse2D.Double();
            for (var figure : figures) {
                ForestRandom.checkpoint();
                if (figure.layer() != FigureLayer.FOREST || ForestFootprint.sapling(figure)) {
                    continue;
                }
                for (var shadow : ForestFootprint.shadows(figure)) {
                    local.setPaint(new ForestShadowPaint(shadow, scratch));
                    ellipse.setFrame(shadow.x() - shadow.rx(), shadow.y() - shadow.ry(),
                            shadow.rx() * 2, shadow.ry() * 2);
                    local.fill(ellipse);
                }
            }
        } finally {
            local.dispose();
        }
        // Все эллипсы уже нанесены до первого ствола: даже тень переднего
        // дерева не может затемнить крону более далёкого.
    }

    private static void trees(Graphics2D pen, WorldBounds area, List<VectorFigure> figures, RasterScratch scratch) {
        var device = (Graphics2D) pen.create();
        try (var paths = new ForestPaths(device, pen.getTransform(), scratch, area, figures)) {
            for (var figure : figures) {
                ForestRandom.checkpoint();
                if (figure.layer() == FigureLayer.FOREST) {
                    paths.tree(figure);
                    TreeCatalog.sample(figure.sample()).blockDraw(paths);
                }
            }
        } finally {
            device.dispose();
        }
    }

    /**
     * Один физический массив для эллипсов и заливок по очереди, плюс
     * короткие переиспользуемые массивы пути. Не живут вместе с полями холмов,
     * гор или грунта.
     * @param padded физическая рабочая область блока
     * @return максимальный рабочий резерв, не включая два внешних ARGB_PRE растра
     */
    public static long scratchBytes(DeviceBounds padded) {
        return Math.addExact(RasterScratch.bytes(padded), ForestPaths.scratchBytes());
    }
}
