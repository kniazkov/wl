package com.kniazkov.war.ui.map.vector.water;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import com.kniazkov.war.ui.map.vector.contour.StripContours;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;

/** Береговой вал, мелководье, глубина, контактная тень и прибой, пока без мелких деталей. */
public final class WaterRenderer {
    private final Shoreline line;
    private final boolean hasWater;

    /**
     * Связывает художник с неизменяемой реальной картой, а не с игровыми приказами.
     * @param topology география открытой воды
     */
    public WaterRenderer(WaterTopology topology) {
        line = new Shoreline(topology);
        hasWater = topology.hasWater();
    }

    WaterRenderer(Shoreline line) {
        this.line = line;
        hasWater = true;
    }

    /**
     * Глобальные логические узлы в пределах фактического рабочего растра.
     * @param area рабочая область в клеточных единицах
     * @return конечный план численного поля и изолиний
     */
    public WaterRenderPlan plan(WorldBounds area) {
        return new WaterRenderPlan(ShorePlan.forArea(area));
    }

    /**
     * Верхняя граница рабочей фазы, не включая два внешних растра.
     * @param plan план художника
     * @return резерв в байтах
     */
    public long scratchBytes(WaterRenderPlan plan) {
        return hasWater ? plan.scratchBytes() : 0;
    }

    /**
     * Рисует все 47 уровней в исходном порядке на готовом грунте.
     * Перо получает разметку в клетках, его состояние остаётся неизменным.
     * @param pen перо работающего растеризатора
     * @param plan рабочая область
     */
    public void draw(Graphics2D pen, WaterRenderPlan plan) {
        WaterTopology.checkpoint();
        if (hasWater) {
            draw(pen, plan.region(), line.materials(plan.shore()).workspace());
        }
    }

    private static void draw(Graphics2D pen, ContourRegion region, ShoreMaterialWorkspace workspace) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            // Порядок enum совпадает с семью последовательными группами
            // исходной палитры. Массив следующего материала не создаётся:
            // один буфер вновь заполняется после возврата последней заливки.
            for (var material : ShoreMaterial.values()) {
                workspace.withMaterial(material, sample -> draw(local, region, material, sample));
            }
        } finally {
            local.dispose();
        }
    }

    private static void draw(Graphics2D pen, ContourRegion region, ShoreMaterial material, ContourSample sample) {
        for (var band : WaterContourBand.bands()) {
            if (band.material() == material) {
                WaterTopology.checkpoint();
                pen.setColor(band.color());
                pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
                StripContours.draw(pen, band.grid(region, sample));
            }
        }
    }
}
