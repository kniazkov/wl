package com.kniazkov.war.ai.response;

import java.util.List;

/** Доступное основание оценки ответа P14. */
public sealed interface ResponseEvaluation {
    /**
     * Готовая контрольная оценка z, например в числовом примере ТЗ.
     * @param score оценка до назначения вероятности
     */
    record Scored(double score) implements ResponseEvaluation {
        /** Проверяет конечность числового тестового входа. */
        public Scored {
            score = score == 0 ? 0 : score;
            if (!Double.isFinite(score)) {
                throw new IllegalArgumentException("Неконечная оценка ответа");
            }
        }
    }

    /**
     * Распределение непосредственных последствий до вычитания базы.
     * @param branches ветви хода, объединяемые по одинаковым последствиям
     */
    record Outcomes(List<ResponseOutcome> branches) implements ResponseEvaluation {
        /** Фиксирует распределение и объединяет одинаковые ветви. */
        public Outcomes {
            branches = OutcomeCanonical.of(branches);
        }
    }

    /**
     * Невозможный ответ, например после потери участника или перекрытия пути.
     * @param reason установленная причина невыполнимости
     */
    record Impossible(String reason) implements ResponseEvaluation {
        /** Требует объяснение вместо фиктивной вероятности. */
        public Impossible {
            if (reason == null || reason.isBlank()) {
                throw new IllegalArgumentException("Не указана причина невозможности ответа");
            }
        }
    }
}
