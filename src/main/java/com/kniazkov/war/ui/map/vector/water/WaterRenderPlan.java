package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourStripPlan;

/**
 * Одна ограниченная область берега; план общий для семи материалов.
 * @param shore числовая область с крайними узлами
 */
public record WaterRenderPlan(ShorePlan shore) {
    /** Проверяет допустимость общей решётки контуров до вычисления полей. */
    public WaterRenderPlan {
        region(shore);
    }

    /** {@return общая глобальная решётка одной изолинии} */
    public ContourRegion region() {
        return region(shore);
    }

    private static ContourRegion region(ShorePlan plan) {
        return new ContourRegion(plan.left(), plan.top(), plan.width(), plan.height());
    }

    /**
     * Blur завершается до числовых материалов, а каждый составной путь
     * освобождается перед построением следующей полосы. Внешние растры
     * блоков резервирует общий растеризатор.
     * @return консервативный максимум живых рабочих массивов
     */
    public long scratchBytes() {
        long materials = 24L * shore.width() * shore.height();
        long path = new ContourStripPlan(region()).scratchBytes();
        return Math.max(ShoreMaterials.scratchBytes(shore), Math.addExact(materials, path));
    }
}
