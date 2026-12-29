package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.ui.map.vector.FigureLayer;
import com.kniazkov.war.ui.map.vector.GroundRoots;
import com.kniazkov.war.ui.map.vector.LandscapeGeometry;
import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.util.concurrent.CancellationException;

/**
 * Мелкое травяное поле, процедурно вычисляемое только в рабочей области.
 * Не хранит отдельные фигуры штрихов, растровые текстуры или полное поле карты.
 */
public final class GrassField {
    // Смещения от центра группы до любой вершины меньше одной клетки.
    private static final int HALO = 1;
    private static final int BLADES = 4;

    private GrassField() {
    }

    /**
     * Рисует шесть составных полупрозрачных контуров в порядке макета.
     * Пересечение штрихов одного оттенка не умножает их непрозрачность.
     * @param pen перо мировой растеризации
     * @param geometry исходная география
     * @param area рабочая область с запасом
     */
    public static void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area) {
        draw(pen, geometry, area, GroundRoots.ALL);
    }

    /**
     * Рисует прежние штрихи, отбрасывая погружённые в новый контур корни.
     * @param pen перо мировой растеризации
     * @param geometry исходная география
     * @param area рабочая область
     * @param roots предикат сухой опоры
     */
    public static void draw(Graphics2D pen, LandscapeGeometry geometry, WorldBounds area, GroundRoots roots) {
        var local = (Graphics2D) pen.create();
        try {
            for (var band : GrassBand.values()) {
                local.setColor(band.color());
                local.fill(batch(geometry, area, band, roots));
            }
        } finally {
            local.dispose();
        }
    }

    static Path2D batch(LandscapeGeometry geometry, WorldBounds area, GrassBand band) {
        return batch(geometry, area, band, GroundRoots.ALL);
    }

    private static Path2D batch(LandscapeGeometry geometry, WorldBounds area, GrassBand band, GroundRoots roots) {
        int left = lower(area.left(), geometry.size());
        int right = upper(area.right(), geometry.size());
        int top = lower(area.top(), geometry.size());
        int bottom = upper(area.bottom(), geometry.size());
        // Единственный примитивный контур цвета; число владельцев ограничено областью и halo.
        var path = new Path2D.Double(Path2D.WIND_NON_ZERO, 512);
        var blade = new GrassBlade();
        var context = new RootContext(geometry, area, roots);
        for (int y = top; y < bottom; y++) {
            checkpoint();
            for (int x = left; x < right; x++) {
                if (geometry.surfaceCell(x, y)) {
                    append(path, context, band, new Cell(x, y), blade);
                }
            }
        }
        return path;
    }

    private static void append(Path2D path, RootContext context, GrassBand band, Cell owner, GrassBlade blade) {
        var random = new MeadowRandom(context.geometry().variation(owner, FigureLayer.MEADOW, band.ordinal(), 0));
        int count = clusters(owner, random);
        for (int i = 0; i < count; i++) {
            double x = owner.x() + random.next();
            double y = owner.y() + random.next();
            double theta = direction(x, y);
            for (int j = 0; j < BLADES; j++) {
                blade.set(random, band, x, y, theta);
                if (blade.allowed(context.geometry(), context.area()) && blade.dry(context.roots())) {
                    blade.append(path);
                }
            }
        }
    }

    private static int clusters(Cell owner, MeadowRandom random) {
        // Мягкая мировая неоднородность дополняет случайное число групп, без сеточного узора.
        double density = 1.2 * Math.sin(owner.x() * 0.41 + owner.y() * 0.27)
                + 0.8 * Math.sin(owner.y() * 0.65 - owner.x() * 0.18);
        return 8 + random.pick(3) + (int) Math.round(density);
    }

    private static double direction(double x, double y) {
        double px = x * RasterScale.CELL_PIXELS;
        double py = y * RasterScale.CELL_PIXELS;
        return 0.7 * Math.sin(px * 0.042 + py * 0.061) + 0.4 * Math.sin(py * 0.13) - 0.21;
    }

    private static int lower(double coordinate, int size) {
        return Math.clamp((int) Math.floor(coordinate) - HALO, 0, size);
    }

    private static int upper(double coordinate, int size) {
        return Math.clamp((int) Math.ceil(coordinate) + HALO, 0, size);
    }

    private record RootContext(LandscapeGeometry geometry, WorldBounds area, GroundRoots roots) {
    }

    private static void checkpoint() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Рисование травы отменено");
        }
    }
}
