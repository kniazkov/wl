package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.response.ResponseEvaluation;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.math.BigDecimal;
import java.util.List;

/** Результат повторной оценки неизменяемого дескриптора на конкретной общей ветви. */
public sealed interface ActionEvaluation {
    /**
     * Действие с полным условным распределением, канонической записью и целями P14.
     * @param proposal канонический ответ одного действия на этой расстановке
     * @param branches точные исходы
     */
    record Available(ResponseProposal proposal, List<ActionBranch> branches) implements ActionEvaluation {
        /** Вероятность не может исчезнуть при проверке совместимости. */
        public Available {
            branches = List.copyOf(branches);
            if (proposal.plan().steps().size() != 1 || proposal.evaluation() instanceof ResponseEvaluation.Impossible
                    || branches.stream().map(ActionBranch::probability).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .compareTo(BigDecimal.ONE) != 0) {
                throw new IllegalArgumentException("Неполное распределение действия");
            }
        }
    }

    /**
     * Действие не подтверждено и не изменяет позицию.
     * @param status невозможное или неизвестное
     */
    record Rejected(ActionStatus status) implements ActionEvaluation {
        /** У успешного действия должно быть распределение. */
        public Rejected {
            if (status == ActionStatus.AVAILABLE) {
                throw new IllegalArgumentException("Нет исходов доступного действия");
            }
        }
    }
}
