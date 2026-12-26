package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.map.Cell;
import java.util.Objects;
import java.util.Set;

/**
 * Готовое предложение модели до отбора, без доступа к полному планировщику или состоянию игры.
 * @param key внешняя стабильная метка предложения (разные навыки могут дать один ответ)
 * @param plan каноническая последовательность шагов
 * @param evaluation оценки или причина невозможности
 * @param requiredTargets обязательные цели этого плана по ТЗ P14
 * @param habits наблюдавшиеся виды решений, в пользу которых говорит этот ответ
 */
public record ResponseProposal(String key, ResponsePlan plan, ResponseEvaluation evaluation,
                               Set<Cell> requiredTargets, Set<HabitPattern> habits) {
    /** Фиксирует метки и проверяет, что обязательная цель действительно есть в плане. */
    public ResponseProposal {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Пустой ключ ответа");
        }
        Objects.requireNonNull(plan, "plan");
        Objects.requireNonNull(evaluation, "evaluation");
        requiredTargets = Set.copyOf(requiredTargets);
        habits = Set.copyOf(habits);
        if (!plan.steps().stream().map(ResponseStep::target).toList().containsAll(requiredTargets)) {
            throw new IllegalArgumentException("Обязательная цель не входит в ответ");
        }
        if (plan.equals(ResponsePlan.NONE) && evaluation instanceof ResponseEvaluation.Impossible) {
            throw new IllegalArgumentException("Отказ от новой операции должен оставаться доступным");
        }
    }
}
