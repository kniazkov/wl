package com.kniazkov.war.ui.map.vector.mountain;

/** Неизменяемый передний склон в глобальной экранной сетке, ещё без маски видимости скалы. */
public final class MountainProjection {
    private final MountainProjectionPlan plan;
    private final MountainProjectionBuffer buffer;

    MountainProjection(MountainProjectionPlan plan, MountainProjectionBuffer buffer) {
        this.plan = plan;
        this.buffer = buffer;
    }

    /** {@return область логических экранных отсчётов} */
    public MountainProjectionPlan plan() {
        return plan;
    }

    /**
     * Исходная мировая ордината видимого источника, до проекции.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return ордината источника в логических пикселях
     */
    public double sourceY(int x, int y) {
        return buffer.source(plan.index(x, y));
    }

    /**
     * Высота видимого исходного отсчёта, отдельно от экранной координаты.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return интерполированная высота в логических пикселях
     */
    public double depth(int x, int y) {
        return buffer.depth(plan.index(x, y));
    }

    /**
     * Тон переднего склона с затемнением уступа и подножия,
     * ограниченный палитрой, но ещё без маски скалы.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return Float32 тон до маски
     */
    public float tone(int x, int y) {
        return buffer.tone(plan.index(x, y));
    }

    /**
     * Признак светлой грани от разрыва источников соседних экранных строк.
     * Добавка +0.105 применяется только после будущей маски видимости,
     * поскольку оригинал корректирует уже записанный Float32 отсчёт.
     * @param x экранная абсцисса
     * @param y экранная ордината
     * @return признак добавки на этой строке
     */
    public boolean boosted(int x, int y) {
        return buffer.boosted(plan.index(x, y));
    }
}
