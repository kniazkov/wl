package com.kniazkov.war.ui.map.vector;

import com.kniazkov.war.core.map.Cell;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** Небольшая сцена пересекает стык четырёх блоков: линия, тень, высокий выступ и крона. */
final class RasterFixture {
    static final int SHADOW = 0;
    static final int LINE = 1;
    static final int PEAK = 2;
    static final int CROWN = 3;
    static final int FAR = 4;
    static final Color GROUND = new Color(0x91A36A);

    private RasterFixture() {
    }

    static VectorScene scene(int size) {
        var geometry = new LandscapeGeometry(SceneFixtures.builder(size).build());
        return new VectorScene(geometry, List.of(
                figure(FigureLayer.FOREST, new Cell(16, 16), CROWN, 16.8, 16.9,
                        new WorldBounds(15, 14.2, 18.2, 17.6)),
                figure(FigureLayer.MOUNTAINS, new Cell(20, 22), PEAK, 16.2, 18.5,
                        new WorldBounds(13.9, 11.2, 18.2, 20)),
                figure(FigureLayer.ROAD, new Cell(15, 15), LINE, 16, 16,
                        new WorldBounds(10, 12, 22, 20)),
                figure(FigureLayer.MEADOW, new Cell(19, 19), SHADOW, 16, 16,
                        new WorldBounds(12, 13, 20, 19)),
                figure(FigureLayer.FOREST, new Cell(size - 1, size - 1), FAR, size - 0.5, size - 0.5,
                        new WorldBounds(size - 1, size - 1, size + 1, size + 1))));
    }

    private static VectorFigure figure(FigureLayer layer, Cell owner, int sample, double x, double y,
                                       WorldBounds bounds) {
        return new VectorFigure(layer, owner, 0, sample, x, y, y, 1, 0, bounds);
    }

    static void draw(Graphics2D g, LandscapeGeometry geometry, WorldBounds area, List<VectorFigure> figures) {
        ground(g, geometry, area);
        for (var figure : figures) {
            paint(g, figure);
        }
    }

    private static void ground(Graphics2D g, LandscapeGeometry geometry, WorldBounds area) {
        g.setColor(GROUND);
        g.fill(new Rectangle2D.Double(0, 0, geometry.size(), geometry.size()));
        int x0 = Math.max(0, (int) Math.floor(area.left()));
        int y0 = Math.max(0, (int) Math.floor(area.top()));
        for (int y = y0; y < Math.min(geometry.size(), Math.ceil(area.bottom())); y++) {
            for (int x = x0; x < Math.min(geometry.size(), Math.ceil(area.right())); x++) {
                var cell = new Cell(x, y);
                if (geometry.hasBridge(cell) || (x + y) % 5 == 0) {
                    g.setColor(new Color(36, 87, 41, 32));
                    g.fill(new Rectangle2D.Double(x + 0.16, y + 0.20, 0.65, 0.38));
                }
            }
        }
    }

    static void paint(Graphics2D g, VectorFigure figure) {
        var local = (Graphics2D) g.create();
        try {
            local.translate(figure.x(), figure.y());
            local.rotate(figure.rotation());
            local.scale(figure.scale(), figure.scale());
            switch (figure.sample()) {
                case SHADOW -> shadow(local);
                case LINE -> line(local);
                case PEAK -> peak(local);
                case CROWN -> crown(local);
                case FAR -> {
                    local.setColor(Color.ORANGE);
                    local.fill(new Rectangle2D.Double(-0.5, -0.5, 1, 1));
                }
                default -> throw new IllegalArgumentException("Неизвестный образец");
            }
        } finally {
            local.dispose();
        }
    }

    private static void shadow(Graphics2D g) {
        g.setColor(new Color(25, 34, 49, 100));
        g.fill(new Ellipse2D.Double(-3.6, -2.6, 7.2, 5.2));
    }

    private static void line(Graphics2D g) {
        var path = new Path2D.Double();
        path.moveTo(-5.8, -3.7);
        path.curveTo(-2.2, -3, 1.2, 3.6, 5.8, 3.6);
        g.setColor(new Color(0xE5B572));
        g.setStroke(new BasicStroke(0.17f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    private static void peak(Graphics2D g) {
        var path = new Path2D.Double();
        path.moveTo(-2.0, 1.2);
        path.lineTo(-0.25, -7.1);
        path.lineTo(1.85, 1);
        path.closePath();
        g.setColor(new Color(0x7E8188));
        g.fill(path);
    }

    private static void crown(Graphics2D g) {
        g.setColor(new Color(0x4F7542));
        g.fill(new Ellipse2D.Double(-1.7, -2.6, 3.1, 2.8));
        g.setColor(new Color(0x7AA050));
        g.fill(new Ellipse2D.Double(-1.25, -2.3, 1.6, 1.7));
    }

    static BufferedImage reference(VectorScene scene, RasterScale scale) {
        // Независимый однопроходный эталон только для 32 × 32 клеток:
        // все фигуры, общая область, никаких выборок, стыков или планов блоков.
        int width = (int) Math.round(32 * 36 * scale.x());
        int height = (int) Math.round(32 * 36 * scale.y());
        int marginX = (int) Math.ceil(2 * 36 * scale.x()) + 4;
        int marginY = (int) Math.ceil(2 * 36 * scale.y()) + 4;
        var image = new BufferedImage(width + 2 * marginX, height + 2 * marginY, BufferedImage.TYPE_INT_ARGB_PRE);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.translate(marginX, marginY);
            g.scale(36 * scale.x(), 36 * scale.y());
            var area = new WorldBounds(-marginX / (36 * scale.x()), -marginY / (36 * scale.y()),
                    (width + marginX) / (36 * scale.x()), (height + marginY) / (36 * scale.y()));
            draw(g, scene.geometry(), area, scene.figures());
        } finally {
            g.dispose();
        }
        return image.getSubimage(marginX, marginY, width, height);
    }
}
