package com.kniazkov.war.ui.map.vector.contour;

import com.kniazkov.war.ui.map.vector.RasterScale;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.Objects;

/** Ограниченная even-odd заливка одной изолинии, по непересекающимся полосам. */
public final class StripContours {
    private StripContours() {
    }

    /**
     * Рисует один уровень текущими цветом и прозрачностью в мировой логической
     * разметке. Преобразование пера — прямой физический масштаб с переносом
     * не меньше 1/4. Больший масштаб контрольного изображения допустим;
     * физические пиксели резервирует владелец изображения.
     * Частично нарисованный буфер при отмене не должен публиковаться.
     * @param pen перо с текущей прозрачностью и с существующим ограничением растра
     * @param grid общий глобальный отсчёт и порог
     */
    public static void draw(Graphics2D pen, ContourGrid grid) {
        Objects.requireNonNull(pen);
        var plan = new ContourStripPlan(grid.region());
        var transform = pen.getTransform();
        validate(transform);
        for (int index = 0; index < plan.count(); index++) {
            draw(pen, grid, plan, index, transform);
        }
    }

    static void draw(Graphics2D pen, ContourGrid grid, ContourStripPlan plan, int index,
                     AffineTransform transform) {
        Contour.checkpoint();
        var clip = clip(plan, index, transform);
        if (clip.isEmpty()) {
            return;
        }
        var local = (Graphics2D) pen.create();
        try {
            // Целочисленная физическая область без сглаживаемой границы;
            // прежний clip сохраняется. Вернуть прежнюю трансформацию важно
            // и для Marlin, и для глобального округления точек контура.
            local.setTransform(new AffineTransform());
            local.clip(clip);
            local.setTransform(transform);
            var contour = Contour.trace(grid.strip(plan.part(index)));
            if (contour.edges() != 0) {
                local.fill(contour.path());
            }
        } finally {
            local.dispose();
        }
    }

    private static void validate(AffineTransform transform) {
        if (!validScale(transform.getScaleX()) || !validScale(transform.getScaleY())
                || transform.getShearX() != 0 || transform.getShearY() != 0
                || !Double.isFinite(transform.getTranslateX()) || !Double.isFinite(transform.getTranslateY())) {
            throw new IllegalArgumentException("Нужно прямое масштабирование контура");
        }
    }

    private static boolean validScale(double scale) {
        return Double.isFinite(scale) && scale >= RasterScale.MIN_RATIO;
    }

    private static Rectangle2D clip(ContourStripPlan plan, int index, AffineTransform transform) {
        var region = plan.region();
        double left = Math.floor(horizontal(region.left(), transform));
        double right = Math.ceil(horizontal(region.left() + region.width() - 1, transform));
        double top = vertical(plan.start(index), transform);
        double end = vertical(plan.end(index), transform);
        // На общей внутренней границе соседние полосы округляют одну и
        // ту же координату; внешние края не обрезают дробные пиксели whole.
        top = index == 0 ? Math.floor(top) : Math.round(top);
        end = index == plan.count() - 1 ? Math.ceil(end) : Math.round(end);
        return new Rectangle2D.Double(left, top, right - left, end - top);
    }

    private static double horizontal(int x, AffineTransform transform) {
        return x * transform.getScaleX() + transform.getTranslateX();
    }

    private static double vertical(int y, AffineTransform transform) {
        return y * transform.getScaleY() + transform.getTranslateY();
    }
}
