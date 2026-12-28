package com.kniazkov.war.ui.map.vector.forest;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.function.BiConsumer;

/** Неизменяемый образец дерева в локальной системе: основание ствола в начале координат. */
public final class TreeSample {
    private static final double AA = 1 / (RasterScale.MIN_RATIO * RasterScale.CELL_PIXELS);
    private final boolean conifer;
    private final List<TreePart> parts;
    private final Rectangle2D outline;

    TreeSample(boolean conifer, List<TreePart> parts) {
        this.conifer = conifer;
        this.parts = List.copyOf(parts);
        outline = parts.getFirst().bounds();
        for (var part : parts) {
            outline.add(part.bounds());
        }
    }

    /** {@return хвойная или лиственная форма} */
    public boolean conifer() {
        return conifer;
    }

    /** {@return число заливок фиксированного векторного образца} */
    public int partCount() {
        return parts.size();
    }

    /**
     * Консервативные границы всех заливок в мировых клетках, включая один
     * физический пиксель сглаживания даже при минимальном масштабе 0.25.
     * Тени будут ограничиваться отдельно в следующем рисующем слое.
     * @param x мировое основание ствола
     * @param y мировое основание ствола
     * @param scale положительный масштаб дерева
     * @param rotation поворот в радианах
     * @return полные границы кроны и ствола с запасом
     */
    public WorldBounds bounds(double x, double y, double scale, double rotation) {
        var b = transform(x, y, scale, rotation).createTransformedShape(outline).getBounds2D();
        return new WorldBounds(b.getMinX() - AA, b.getMinY() - AA, b.getMaxX() + AA, b.getMaxY() + AA);
    }

    /**
     * Рисует упорядоченные заливки в мировой системе, не изменяя состояние переданного пера.
     * @param pen перо карты в клетках
     * @param x мировое основание ствола
     * @param y мировое основание ствола
     * @param scale положительный масштаб
     * @param rotation поворот в радианах
     */
    public void draw(Graphics2D pen, double x, double y, double scale, double rotation) {
        var local = (Graphics2D) pen.create();
        try {
            local.transform(transform(x, y, scale, rotation));
            for (var part : parts) {
                part.draw(local);
            }
        } finally {
            local.dispose();
        }
    }

    private static AffineTransform transform(double x, double y, double scale, double rotation) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(scale) || scale <= 0
                || !Double.isFinite(rotation)) {
            throw new IllegalArgumentException("Недопустимое преобразование дерева");
        }
        var result = AffineTransform.getTranslateInstance(x, y);
        result.rotate(rotation);
        result.scale(scale / RasterScale.CELL_PIXELS, scale / RasterScale.CELL_PIXELS);
        return result;
    }

    void blockDraw(ForestPaths paths) {
        for (var part : parts) {
            paths.draw(part);
        }
    }

    // Только читающий обход для числового эталона: мутабельный Path2D не утекает из образца.
    void visit(BiConsumer<Color, PathIterator> consumer) {
        for (var part : parts) {
            consumer.accept(part.color(), part.points());
        }
    }
}
