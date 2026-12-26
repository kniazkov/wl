package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.graph.PositionGraph;
import com.kniazkov.war.ai.habit.HabitPass;
import com.kniazkov.war.ai.habit.HabitWeights;

/**
 * Вход P15 для одного наблюдателя.
 * @param initial исходный прогноз P14 (уточнённый результат допускается: всегда читаем только исходное q)
 * @param habits результат P02 для этой же предполагаемой позиции
 */
public record HabitResponseQuery(ResponseForecast initial, HabitWeights habits) {
    /**
     * Собирает стареющие наблюдения из графа, не читая память другой стороны.
     * @param initial одноуровневый прогноз соперника
     * @param graph открытые сведения наблюдателя
     * @return независимый вход уточнения
     */
    public static HabitResponseQuery of(ResponseForecast initial, PositionGraph graph) {
        if (initial.actor() == graph.key().observer()) {
            throw new IllegalArgumentException("Нельзя уточнять собственные решения как наблюдения соперника");
        }
        return new HabitResponseQuery(initial, HabitPass.INSTANCE.analyze(graph));
    }
}
