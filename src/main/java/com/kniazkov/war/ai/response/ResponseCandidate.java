package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.map.Cell;
import java.util.HashSet;
import java.util.Set;

/**
 * Один канонический ответ после объединения одинаковых предложений.
 * @param plan последовательность шагов
 * @param keys внешние метки всех совпавших предложений
 * @param evaluation общее основание оценки
 * @param requiredTargets обязательные цели, которые были отмечены в предложениях
 * @param habits виды наблюдаемых решений, поддерживающие этот вариант
 */
public record ResponseCandidate(ResponsePlan plan, Set<String> keys, ResponseEvaluation evaluation,
                                Set<Cell> requiredTargets, Set<HabitPattern> habits) {
    /** Фиксирует каноническую запись и метки. */
    public ResponseCandidate {
        keys = Set.copyOf(keys);
        requiredTargets = Set.copyOf(requiredTargets);
        habits = Set.copyOf(habits);
    }

    static ResponseCandidate of(ResponseProposal proposal) {
        return new ResponseCandidate(proposal.plan(), Set.of(proposal.key()), proposal.evaluation(),
                proposal.requiredTargets(), proposal.habits());
    }

    ResponseCandidate merge(ResponseCandidate other) {
        if (!plan.equals(other.plan) || !evaluation.equals(other.evaluation)) {
            throw new IllegalArgumentException("Несогласованные последствия одного канонического ответа");
        }
        return new ResponseCandidate(plan, union(keys, other.keys), evaluation,
                union(requiredTargets, other.requiredTargets), union(habits, other.habits));
    }

    private static <T> Set<T> union(Set<T> first, Set<T> second) {
        var result = new HashSet<>(first);
        result.addAll(second);
        return Set.copyOf(result);
    }
}
