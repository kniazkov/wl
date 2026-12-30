package com.kniazkov.war.ui.map.vector.river;

import com.kniazkov.war.ui.map.vector.water.ShoreField;
import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import com.kniazkov.war.ui.map.vector.water.Shoreline;

/** Общий индекс численного поля и ограниченные региональные запросы. */
public final class RiverLandscapeField {
    private final RiverPerspective perspective;
    private final Shoreline shoreline;

    /**
     * Подготавливает перспективный индекс и принятую береговую кромку.
     * @param geometry принятая геометрия русла
     */
    public RiverLandscapeField(RiverGeometry geometry) {
        this(geometry, new Shoreline(geometry.topology().geography()));
    }

    RiverLandscapeField(RiverGeometry geometry, Shoreline shoreline) {
        perspective = new RiverPerspective(geometry);
        this.shoreline = shoreline;
    }

    /** {@return неизменяемая перспектива русла} */
    public RiverPerspective perspective() {
        return perspective;
    }

    /**
     * Одна ограниченная область с принятым водным полем.
     * Осевые отсчёты вычисляются из общего индекса по запросу.
     * @param plan регион логических отсчётов
     * @return неизменяемая область
     */
    public RiverField region(ShorePlan plan) {
        RiverCancellation.check();
        return region(shoreline.sample(plan));
    }

    // Повторно используем уже живой морской снимок в маске деталей.
    RiverField region(ShoreField shore) {
        return new RiverField(perspective, shoreline, shore);
    }

    /**
     * Одна региональная фаза всех материалов. Морское и речное поля
     * разделяют один неизменяемый ShoreField и одну таблицу шума.
     * @param plan ограниченная мировая область
     * @return неизменяемый источник материалов
     */
    public RiverMaterials materials(ShorePlan plan) {
        RiverCancellation.check();
        var sea = shoreline.materials(plan);
        var field = new RiverField(perspective, shoreline, sea.shore());
        return new RiverMaterials(perspective, field, sea, shoreline::noiseAt);
    }

    double waveNoise(double x, double y) {
        return shoreline.noiseAt(x, y);
    }

    /** {@return численная полезная нагрузка общего индекса и таблицы шума} */
    public long bytes() {
        return perspective.bytes() + shoreline.indexBytes();
    }

    /** {@return пик численной нагрузки подготовки, отдельно от рабочих регионов} */
    public long preparationBytes() {
        return Math.max(perspective.preparationBytes(), bytes());
    }

    /**
     * Максимальный резерв численной фазы региона. Все большие массивы
     * принадлежат существующему Shoreline, новых полноразмерных полей нет.
     * @param plan рабочий регион
     * @return полезная нагрузка рабочих массивов
     */
    public static long scratchBytes(ShorePlan plan) {
        return Shoreline.scratchBytes(plan);
    }
}
