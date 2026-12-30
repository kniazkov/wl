package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.DeviceBounds;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.util.function.DoubleBinaryOperator;

/** Общие полосы и строгая маска физических центров для нового речного художника. */
public final class ShoreDetailMask {
    private ShoreDetailMask() {
    }

    /**
     * Возвращает каноническую полосу, не зависящую от соседнего запроса.
     * @param plan ограниченный план
     * @param index номер полосы
     * @return мировая полоса
     */
    public static ShorePlan core(ShoreDetailPlan plan, int index) {
        return plan.core(index);
    }

    /**
     * Физические границы непересекающихся полос.
     * @param plan ограниченный план
     * @param index номер полосы
     * @param transform масштаб и смещение мировых логических пикселей
     * @return физические границы или null для пустой полосы
     */
    public static DeviceBounds bounds(ShoreDetailPlan plan, int index, AffineTransform transform) {
        return ShoreDetailRenderer.bounds(plan, index, plan.core(index), transform);
    }

    /**
     * Выбирает строго положительный либо строго отрицательный отсчёт.
     * @param bounds физическая область
     * @param transform преобразование мира
     * @param distance источник знакового расстояния
     * @param wet положительная сторона
     * @return пиксельный путь
     */
    public static Path2D.Float clip(DeviceBounds bounds, AffineTransform transform,
                                    DoubleBinaryOperator distance, boolean wet) {
        return new ShoreSideClip(bounds, transform, (x, y) -> {
            double d = distance.applyAsDouble(x, y);
            return d > 0 ? ShoreField.Side.WATER : d < 0 ? ShoreField.Side.LAND : ShoreField.Side.EDGE;
        }, wet ? ShoreField.Side.WATER : ShoreField.Side.LAND).path();
    }

    /**
     * Консервативная ёмкость одного пути физической маски.
     * @param width ширина
     * @param height высота
     * @return байты полезной нагрузки
     */
    public static long scratchBytes(long width, long height) {
        return ShoreSideClip.scratchBytes(width, height);
    }
}
