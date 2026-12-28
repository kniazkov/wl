package com.kniazkov.war.ui.map.vector.water;

import java.util.Objects;

/** Подготавливает только ограниченные исходные поля из принятой топологии открытой воды. */
public final class ShoreBase {
    private final ShoreSource source;

    /**
     * Связывает вычислитель с неизменяемой картой, не с состоянием партии.
     * @param topology принятая топология воды и устьев
     */
    public ShoreBase(WaterTopology topology) {
        this(ShoreSource.of(Objects.requireNonNull(topology)));
    }

    ShoreBase(ShoreSource source) {
        this.source = Objects.requireNonNull(source);
    }

    /**
     * Вычисляет независимый снимок целых логических узлов.
     * За истинной границей сетки возвращается ближайший отсчёт; это не новый берег.
     * @param plan рабочая область
     * @return неизменяемые сглаженное расстояние и веса
     */
    public ShoreBaseField sample(ShorePlan plan) {
        WaterTopology.checkpoint();
        // Расширенные массивы живут только внутри этого вызова. Веса
        // выделяются позже, после окончания всех шести проходов.
        var buffer = new ShoreBuffer(plan);
        distances(plan, buffer);
        buffer.beginWeights();
        weights(plan, buffer);
        return buffer.publish();
    }

    private void distances(ShorePlan plan, ShoreBuffer buffer) {
        var window = ShoreWindow.of(plan, source);
        var raw = new float[Math.multiplyExact(window.width(), window.height())];
        var sampler = new ShoreSampler(source);
        for (int y = window.top(); y < window.bottom(); y++) {
            WaterTopology.checkpoint();
            for (int x = window.left(); x < window.right(); x++) {
                raw[window.index(x, y)] = sampler.distance(x, y);
            }
        }
        // Зависимость каждого результата по каждой оси ограничена
        // 14+11+9 узлами; искусственный край рабочего окна не достигает обрезки.
        ShoreBlur.smooth(raw, window);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            WaterTopology.checkpoint();
            int sourceY = source.y(y);
            for (int x = plan.left(); x < plan.right(); x++) {
                buffer.distance(plan.index(x, y), raw[window.index(source.x(x), sourceY)]);
            }
        }
    }

    private void weights(ShorePlan plan, ShoreBuffer buffer) {
        var sampler = new ShoreSampler(source);
        for (int y = plan.top(); y < plan.bottom(); y++) {
            WaterTopology.checkpoint();
            int sourceY = source.y(y);
            for (int x = plan.left(); x < plan.right(); x++) {
                sampler.weights(source.x(x), sourceY, buffer, plan.index(x, y));
            }
        }
    }
}
