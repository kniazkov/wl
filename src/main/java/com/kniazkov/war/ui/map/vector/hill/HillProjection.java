package com.kniazkov.war.ui.map.vector.hill;

/** Неизменяемая выборка видимой поверхности для последующего рисования и укрытия объектов. */
public final class HillProjection {
    private final HillProjectionPlan plan;
    private final HillProjectionBuffer buffer;

    HillProjection(HillProjectionPlan plan, HillProjectionBuffer buffer) {
        // Буфер заморожен после завершения построения; массивы наружу не выдаются.
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return мировая логическая область выборки и её бюджет} */
    public HillProjectionPlan plan() {
        return plan;
    }

    /**
     * Сила света/тени после затухания к равнине.
     * @param x глобальная логическая абсцисса
     * @param y глобальная логическая экранная ордината
     * @return signed значение освещённости
     */
    public float shade(int x, int y) {
        return buffer.shade(plan.index(x, y));
    }

    /**
     * Исходная мировая ордината видимого участка склона до проекции (не искажённая затуханием света).
     * @param x глобальная логическая абсцисса
     * @param y глобальная логическая экранная ордината
     * @return ордината видимого источника
     */
    public double sourceY(int x, int y) {
        return buffer.source(plan.index(x, y));
    }

    /**
     * Вертикальный подъём видимой поверхности; пригоден для сравнения с дорогой или руслом.
     * @param x глобальная логическая абсцисса
     * @param y глобальная логическая экранная ордината
     * @return положительная разница исходной и экранной ординаты
     */
    public double depth(int x, int y) {
        return sourceY(x, y) - y;
    }
}
