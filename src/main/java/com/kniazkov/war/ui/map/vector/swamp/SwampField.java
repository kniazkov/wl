package com.kniazkov.war.ui.map.vector.swamp;

import com.kniazkov.war.ui.map.vector.water.ShorePlan;
import java.awt.Rectangle;
import java.util.List;

/** Неизменяемые три Float32 поля; память ограничена одним региональным запросом. */
public final class SwampField {
    private final ShorePlan plan;
    private final float[][] values;

    private SwampField(ShorePlan plan) {
        this.plan = plan;
        values = new float[SwampMaterial.values().length][plan.width() * plan.height()];
    }

    static SwampField calculate(ShorePlan plan, SwampSampler sampler, List<SwampPatch> patches,
                                Rectangle domain) {
        var result = new SwampField(plan);
        var neighborhood = new SwampNeighborhood(plan, patches);
        for (int y = Math.max(plan.top(), domain.y); y < Math.min(plan.bottom(), domain.y + domain.height); y++) {
            SwampNeighborhood.checkpoint();
            for (int x = Math.max(plan.left(), domain.x); x < Math.min(plan.right(), domain.x + domain.width); x++) {
                var sample = sampler.at(x, y, neighborhood.at(x, y));
                result.put(x, y, sample);
            }
        }
        return result;
    }

    private void put(int x, int y, SwampPoint sample) {
        int k = index(x, y);
        values[SwampMaterial.WET.ordinal()][k] = sample.wet();
        values[SwampMaterial.TONE.ordinal()][k] = sample.tone();
        values[SwampMaterial.POOLS.ordinal()][k] = sample.pools();
    }

    private int index(int x, int y) {
        if (x < plan.left() || x >= plan.right() || y < plan.top() || y >= plan.bottom()) {
            throw new IndexOutOfBoundsException("Отсчёт вне поля болота");
        }
        return (y - plan.top()) * plan.width() + x - plan.left();
    }

    /** {@return неизменяемый план мировой сетки} */
    public ShorePlan plan() {
        return plan;
    }

    /**
     * Один Float32 отсчёт. Декоративная лужа не является клеткой воды.
     * @param material материал
     * @param x мировая колонка логических пикселей
     * @param y мировая строка логических пикселей
     * @return численное значение в диапазоне 0..1
     */
    public float at(SwampMaterial material, int x, int y) {
        return values[material.ordinal()][index(x, y)];
    }

    static long bytes(ShorePlan plan) {
        return 3L * Float.BYTES * plan.width() * plan.height();
    }
}
