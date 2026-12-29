package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.util.function.Consumer;

/** Региональный художник деталей; каждый физический пиксель принадлежит ровно одной полосе. */
final class ShoreDetailRenderer {
    private final Shoreline line;

    ShoreDetailRenderer(Shoreline line) {
        this.line = line;
    }

    // Перо использует мировые логические пиксели (не клетки); масштаб ОС уже применён.
    void draw(Graphics2D pen, ShoreDetailPlan plan, Painter... painters) {
        var transform = pen.getTransform();
        validate(transform);
        for (int i = 0; i < plan.count(); i++) {
            WaterTopology.checkpoint();
            var core = plan.core(i);
            var bounds = bounds(plan, i, core, transform);
            if (bounds != null) {
                strip(pen, transform, bounds, new ShoreDetailField(core, line), painters);
            }
        }
        WaterTopology.checkpoint();
    }

    private static void strip(Graphics2D pen, AffineTransform transform, DeviceBounds bounds,
                              ShoreDetailField field, Painter... painters) {
        // Независимые физические полосы не пересекаются. Внутри полосы
        // сохраняем порядок всех фаз; поле читается повторно, путь каждой
        // отдельной фазы освобождается до следующей.
        for (var painter : painters) {
            for (var side : new ShoreField.Side[]{ShoreField.Side.LAND, ShoreField.Side.WATER}) {
                WaterTopology.checkpoint();
                paintSide(pen, transform, bounds, field, side, painter);
            }
        }
    }

    private static void paintSide(Graphics2D pen, AffineTransform transform, DeviceBounds bounds,
                                  ShoreDetailField field, ShoreField.Side side, Painter painter) {
        var local = (Graphics2D) pen.create();
        try {
            var clip = new ShoreSideClip(bounds, transform, (x, y) -> field.river(x, y)
                    ? ShoreField.Side.EDGE : field.shore().side(x, y), side);
            local.setTransform(new AffineTransform());
            local.clip(clip.path());
            local.setTransform(transform);
            painter.paint(field, side, new Canvas(local, field.owners()));
        } finally {
            local.dispose();
        }
    }

    static DeviceBounds bounds(ShoreDetailPlan plan, int index, ShorePlan core, AffineTransform transform) {
        int left = exact(Math.floor(horizontal(core.left(), transform)));
        int right = exact(Math.ceil(horizontal(core.right() - 1, transform)));
        double top = vertical(core.top(), transform);
        double bottom = vertical(core.bottom() - 1, transform);
        int first = index == 0 ? exact(Math.floor(top)) : Math.toIntExact(Math.round(top));
        int end = index == plan.count() - 1 ? exact(Math.ceil(bottom)) : Math.toIntExact(Math.round(bottom));
        return left < right && first < end ? new DeviceBounds(left, first, right, end) : null;
    }

    private static int exact(double value) {
        return Math.toIntExact((long) value);
    }

    private static double horizontal(int x, AffineTransform transform) {
        return x * transform.getScaleX() + transform.getTranslateX();
    }

    private static double vertical(int y, AffineTransform transform) {
        return y * transform.getScaleY() + transform.getTranslateY();
    }

    private static void validate(AffineTransform transform) {
        if (transform.getShearX() != 0 || transform.getShearY() != 0
                || !valid(transform.getScaleX()) || !valid(transform.getScaleY())
                || !Double.isFinite(transform.getTranslateX()) || !Double.isFinite(transform.getTranslateY())) {
            throw new IllegalArgumentException("Нужно прямое масштабирование береговых деталей");
        }
    }

    private static boolean valid(double scale) {
        return Double.isFinite(scale) && scale >= RasterScale.MIN_RATIO && scale <= 3.000000001;
    }

    /** Один вызов для стороны полосы; порядок цветов оригинала задаёт вызывающий художник. */
    @FunctionalInterface
    interface Painter {
        void paint(ShoreDetailField field, ShoreField.Side side, Canvas canvas);
    }

    /** Перо ограниченной полосы, одновременно только один путь деталей. */
    static final class Canvas {
        private final Graphics2D pen;
        private final int owners;
        private ShoreDetailPath path;

        Canvas(Graphics2D pen, ShorePlan owners) {
            this.pen = pen;
            this.owners = Math.multiplyExact(owners.width(), owners.height());
        }

        void compound(Color color, float opacity, Consumer<ShoreDetailPath> draw) {
            fill(color, opacity, draw, owners);
        }

        // Камни заполняются по одной грани: огромный compound path не нужен.
        void single(Color color, float opacity, Consumer<ShoreDetailPath> draw) {
            fill(color, opacity, draw, 1);
        }

        private void fill(Color color, float opacity, Consumer<ShoreDetailPath> draw, int capacity) {
            WaterTopology.checkpoint();
            // Путь переиспользуется между цветами и отдельными камнями;
            // в одном Canvas он не может расти или удерживать прежние фигуры.
            if (path == null) {
                path = new ShoreDetailPath(capacity);
            }
            path.reset();
            draw.accept(path);
            WaterTopology.checkpoint();
            pen.setColor(color);
            pen.setComposite(AlphaComposite.SrcOver.derive(opacity));
            pen.fill(path.path());
        }
    }
}
