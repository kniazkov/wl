package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourStripPlan;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;

/**
 * Ограниченный план художника русла с одной решёткой девяти материалов.
 * @param shore область численного поля
 */
public record RiverRenderPlan(ShorePlan shore) {
    /** Проверяет допустимость размеров до создания рабочих массивов. */
    public RiverRenderPlan {
        region(shore);
    }

    /** {@return решётка в неизменяемых мировых координатах} */
    public ContourRegion region() {
        return region(shore);
    }

    private static ContourRegion region(ShorePlan plan) {
        return new ContourRegion(plan.left(), plan.top(), plan.width(), plan.height());
    }

    /**
     * Сглаживание завершено до заливок. Во время каждой заливки живы
     * пять общих Float32 полей, один материал и один контур полосы.
     * @return рабочий резерв без внешних растров и общего индекса
     */
    public long scratchBytes() {
        long material = 24L * shore.width() * shore.height();
        long contour = new ContourStripPlan(region()).scratchBytes();
        return Math.max(RiverMaterials.scratchBytes(shore), Math.addExact(material, contour));
    }
}
