package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.RasterScale;
import com.kniazkov.war.ui.map.vector.WorldBounds;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;
import com.kniazkov.war.ui.map.vector.contour.ContourSample;
import com.kniazkov.war.ui.map.vector.contour.StripContours;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.util.Objects;

/** Векторные береговые и речные заливки; без бликов, камней и игровых значков. */
public final class RiverRenderer {
    private final RiverLandscapeField field;

    /**
     * Использует уже подготовленную неизменяемую общую географию.
     * @param field численное поле реки и открытой воды
     */
    public RiverRenderer(RiverLandscapeField field) {
        this.field = Objects.requireNonNull(field);
    }

    /**
     * Планирует рабочую область, включая крайние узлы общей сетки.
     * @param area область в клеточных единицах
     * @return план последовательных заливок
     */
    public RiverRenderPlan plan(WorldBounds area) {
        return new RiverRenderPlan(ShorePlan.forArea(area));
    }

    /**
     * Резерв рабочих массивов каждой фазы.
     * @param plan план художника
     * @return байты без внешних растров и общего индекса
     */
    public long scratchBytes(RiverRenderPlan plan) {
        return plan.scratchBytes();
    }

    /**
     * Накладывает все 60 заливок на готовый грунт. Состояние родительского
     * пера не меняется; при отмене незавершённый буфер не публикуется.
     * @param pen перо с преобразованием клеточной разметки
     * @param plan область художника
     */
    public void draw(Graphics2D pen, RiverRenderPlan plan) {
        RiverCancellation.check();
        draw(pen, plan.region(), field.materials(plan.shore()).workspace());
    }

    private static void draw(Graphics2D pen, ContourRegion region, RiverMaterialWorkspace workspace) {
        var local = (Graphics2D) pen.create();
        try {
            local.scale(1.0 / RasterScale.CELL_PIXELS, 1.0 / RasterScale.CELL_PIXELS);
            // Перезаполняем один массив только при переходе к следующему материалу.
            for (var material : RiverContourBand.order()) {
                workspace.withMaterial(material, sample -> draw(local, region, material, sample));
            }
        } finally {
            local.dispose();
        }
    }

    private static void draw(Graphics2D pen, ContourRegion region, RiverMaterial material, ContourSample sample) {
        for (var band : RiverContourBand.bands()) {
            if (band.material() == material) {
                RiverCancellation.check();
                pen.setColor(band.color());
                pen.setComposite(AlphaComposite.SrcOver.derive(band.opacity()));
                StripContours.draw(pen, band.grid(region, sample));
            }
        }
    }
}
