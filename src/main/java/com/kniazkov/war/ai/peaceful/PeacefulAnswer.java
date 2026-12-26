package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.ai.composition.ActionEvaluation;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.List;
import java.util.Set;

/**
 * Один физический ответ и все эквивалентные исходные описания до последующего выбора.
 * @param representative устойчивый переоцениваемый дескриптор
 * @param proposal каноническое предложение с объединёнными признаками
 * @param reasons актуальные объединённые причины
 * @param equivalents первоначальные эквивалентные дескрипторы до объединения причин
 */
public record PeacefulAnswer(PeacefulAction representative, ResponseProposal proposal,
                             Set<PeacefulReason> reasons, List<PeacefulAction> equivalents) {
    /** Прежняя эквивалентность не означает гарантии эквивалентности другой ветви. */
    public PeacefulAnswer {
        reasons = Set.copyOf(reasons);
        equivalents = List.copyOf(equivalents);
    }

    static PeacefulAnswer of(PeacefulAttempt attempt) {
        var available = (ActionEvaluation.Available) attempt.evaluation().action();
        return new PeacefulAnswer(attempt.action(), available.proposal(), attempt.evaluation().reasons(),
                List.of(attempt.action()));
    }
}
