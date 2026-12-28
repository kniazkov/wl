package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;

/**
 * Пиксельная маска общей знаковой геометрии. Проверяется центр физического
 * пикселя, а не весь охват фигуры: тонкая пена может касаться воды у самой
 * кромки. Сглаживание деталей остаётся обычным Java2D; знак маски строгий.
 */
final class ShoreSideClip {
    private final DeviceBounds bounds;
    private final AffineTransform transform;
    private final Sample sample;
    private final ShoreField.Side side;

    ShoreSideClip(DeviceBounds bounds, AffineTransform transform, Sample sample, ShoreField.Side side) {
        if (side == ShoreField.Side.EDGE) {
            throw new IllegalArgumentException("Нет внутренности нулевой границы");
        }
        this.bounds = bounds;
        this.transform = new AffineTransform(transform);
        this.sample = sample;
        this.side = side;
    }

    static long scratchBytes(long width, long height) {
        // В чередующейся строке максимум ceil(width/2) непересекающихся
        // серий. Четыре вершины и CLOSE: пять типов и десять float.
        return Math.multiplyExact(45L, Math.multiplyExact((width + 1) / 2, height));
    }

    Path2D.Float path() {
        int capacity = Math.toIntExact(scratchBytes(bounds.width(), bounds.height()) / 9);
        var path = new Path2D.Float(Path2D.WIND_NON_ZERO, capacity);
        for (int y = bounds.top(); y < bounds.bottom(); y++) {
            WaterTopology.checkpoint();
            row(path, y);
        }
        return path;
    }

    private void row(Path2D.Float path, int y) {
        double worldY = (y + .5 - transform.getTranslateY()) / transform.getScaleY();
        int x = bounds.left();
        while (x < bounds.right()) {
            if (!matches(x, worldY)) {
                x++;
                continue;
            }
            int start = x++;
            while (x < bounds.right() && matches(x, worldY)) {
                x++;
            }
            path.moveTo(start, y);
            path.lineTo(x, y);
            path.lineTo(x, y + 1);
            path.lineTo(start, y + 1);
            path.closePath();
        }
    }

    private boolean matches(int x, double y) {
        double worldX = (x + .5 - transform.getTranslateX()) / transform.getScaleX();
        return sample.side(worldX, y) == side;
    }

    /** Источник строгой стороны, где исключённое русло возвращает EDGE. */
    @FunctionalInterface
    interface Sample {
        ShoreField.Side side(double x, double y);
    }
}
