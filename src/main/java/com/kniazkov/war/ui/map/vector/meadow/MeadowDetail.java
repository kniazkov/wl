package com.kniazkov.war.ui.map.vector.meadow;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Неизменяемый локальный образец из упорядоченных заливок.
 * Хранится один раз в каталоге и безопасно разделяется независимыми растеризаторами.
 */
public final class MeadowDetail {
    private final List<DetailPart> parts;
    private final Rectangle2D bounds;
    private final int shadows;

    MeadowDetail(List<DetailPart> parts, int shadows) {
        this.parts = parts;
        this.shadows = shadows;
        // Объединяем именно полные контуры, включая предварительно расширенные штрихи.
        var rectangle = parts.getFirst().shape().getBounds2D();
        for (var part : parts) {
            rectangle.add(part.shape().getBounds2D());
        }
        bounds = rectangle;
    }

    /**
     * Консервативные полные геометрические границы после преобразования в мировые клетки.
     * Физическое округление наружу и запас сглаживания обеспечивает блочная растеризация.
     * @param x мировая абсцисса установки
     * @param y мировая ордината установки
     * @param scale положительный масштаб
     * @param rotation угол в радианах
     * @return полная область, включая тень и штрихи
     */
    public WorldBounds bounds(double x, double y, double scale, double rotation) {
        var rectangle = transform(x, y, scale, rotation).createTransformedShape(bounds).getBounds2D();
        return new WorldBounds(rectangle.getMinX(), rectangle.getMinY(), rectangle.getMaxX(), rectangle.getMaxY());
    }

    /**
     * Рисует образец в мировых клетках, сохраняя состояние переданного пера.
     * @param pen перо мирового рисунка
     * @param x мировая абсцисса установки
     * @param y мировая ордината установки
     * @param scale положительный масштаб
     * @param rotation угол в радианах
     */
    public void draw(Graphics2D pen, double x, double y, double scale, double rotation) {
        var local = (Graphics2D) pen.create();
        try {
            local.transform(transform(x, y, scale, rotation));
            for (var part : parts) {
                local.setColor(part.color());
                local.fill(part.shape());
            }
        } finally {
            local.dispose();
        }
    }

    private static AffineTransform transform(double x, double y, double scale, double rotation) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(scale) || scale <= 0
                || !Double.isFinite(rotation)) {
            throw new IllegalArgumentException("Недопустимое преобразование детали");
        }
        var result = AffineTransform.getTranslateInstance(x, y);
        result.rotate(rotation);
        result.scale(scale / RasterScale.CELL_PIXELS, scale / RasterScale.CELL_PIXELS);
        return result;
    }

    int shadows() {
        return shadows;
    }

    /** {@return число компактных заливок образца} */
    public int partCount() {
        return parts.size();
    }
}
