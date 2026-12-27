package com.kniazkov.war.ui.map.vector.mountain;

import com.kniazkov.war.ui.map.vector.contour.Contour;
import com.kniazkov.war.ui.map.vector.contour.ContourRegion;

/**
 * Рабочая область гор, включая запас контакта и осыпи за пределами контура.
 * @param scree план осыпи с исходной областью изображения
 */
public record MountainRenderPlan(MountainScreePlan scree) {
    /** Проверяет ограниченную область общей изолинии. */
    public MountainRenderPlan {
        region(scree.area());
    }

    /** {@return сетка только рабочего изображения, без исходного запаса контакта} */
    public ContourRegion region() {
        return region(scree.area());
    }

    private static ContourRegion region(MountainProjectionPlan plan) {
        return new ContourRegion(plan.left(), plan.top(), plan.width(), plan.height());
    }

    /**
     * Одновременно живут только расширенная маска, контакт и один составной путь.
     * Исходная проекция уже не нужна, путь осыпи рисуется после всех уровней.
     * @return консервативные байты фазы контуров
     */
    public long contourPhaseBytes() {
        return Math.addExact(scree.contacts().scratchBytes(), Contour.scratchBytes(region()));
    }
}
