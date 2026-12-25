package com.kniazkov.war.ai.habit;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.util.Map;

/**
 * Неизменяемый результат P02 для текущего раунда одного наблюдателя.
 * @param weights суммы весов по сопернику, действию и открытой ситуации
 */
public record HabitWeights(Map<Decision, Double> weights) {
    /** Отделяет результат от рабочей карты суммирования. */
    public HabitWeights {
        weights = Map.copyOf(weights);
    }

    /**
     * Возвращает вес только наблюдений в аналогичной ситуации.
     * @param opponent рассматриваемый соперник
     * @param action вариант решения
     * @param context текущая ситуация
     * @return суммарный вес, ноль если наблюдений нет
     */
    public double weight(Side opponent, HabitAction action, HabitContext context) {
        return weights.getOrDefault(new Decision(opponent, action, context), 0.0);
    }

    /**
     * Ключ группы наблюдений.
     * @param opponent рассматриваемый соперник
     * @param action вариант действия
     * @param context похожая ситуация
     */
    public record Decision(Side opponent, HabitAction action, HabitContext context) {
    }
}
