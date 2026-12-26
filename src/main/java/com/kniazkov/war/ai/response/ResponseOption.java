package com.kniazkov.war.ai.response;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Objects;

/**
 * Одна строка результата, включая исключённые варианты для объяснения границ модели.
 * @param candidate канонический ответ и метки предложений
 * @param score показатели оценки, пусто для невозможного
 * @param status причина включения или исключения
 * @param weight начальный относительный вес w
 * @param initial исходная вероятность q
 * @param observations суммарный вес W наблюдений в пользу данного ответа
 * @param probability уточнённая вероятность p (до P15 равна q)
 */
public record ResponseOption(ResponseCandidate candidate, Optional<ResponseScore> score, Status status,
                             BigDecimal weight, BigDecimal initial, BigDecimal observations, BigDecimal probability) {
    /** Проверяет согласованность статуса и вероятностей одной строки. */
    public ResponseOption {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(score, "score");
        Objects.requireNonNull(status, "status");
        if (weight.signum() < 0 || observations.signum() < 0 || !validProbability(initial)
                || !validProbability(probability)) {
            throw new IllegalArgumentException("Недопустимый вес или вероятность ответа");
        }
        if ((status == Status.IMPOSSIBLE) == score.isPresent()
                || !matchesStatus(status, weight, initial, observations, probability)) {
            throw new IllegalArgumentException("Статус не соответствует оценке и вероятности ответа");
        }
    }

    private static boolean matchesStatus(Status status, BigDecimal weight, BigDecimal initial,
                                         BigDecimal observations, BigDecimal probability) {
        if (status == Status.INCLUDED) {
            return weight.signum() > 0 && initial.signum() > 0 && probability.signum() > 0;
        }
        return weight.signum() == 0 && initial.signum() == 0
                && observations.signum() == 0 && probability.signum() == 0;
    }

    private static boolean validProbability(BigDecimal value) {
        return value.signum() >= 0 && value.compareTo(BigDecimal.ONE) <= 0;
    }

    /** Статус конечного ответа. */
    public enum Status {
        /** Ответ входит в распределение. */
        INCLUDED,
        /** Допустимый, но пропущен из-за ограничения конечной модели. */
        OMITTED,
        /** Невозможный в рассматриваемой позиции. */
        IMPOSSIBLE
    }

    static ResponseOption excluded(ResponseCandidate candidate, Optional<ResponseScore> score) {
        return new ResponseOption(candidate, score, score.isPresent() ? Status.OMITTED : Status.IMPOSSIBLE,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    ResponseOption include(BigDecimal w, BigDecimal q) {
        return new ResponseOption(candidate, score, Status.INCLUDED, w, q, BigDecimal.ZERO, q);
    }

    ResponseOption refine(BigDecimal observed, BigDecimal total) {
        if (status != Status.INCLUDED) {
            return this;
        }
        var numerator = ProbabilityMath.add(ProbabilityMath.PRIOR.multiply(initial), observed);
        var p = ProbabilityMath.divide(numerator, total);
        return new ResponseOption(candidate, score, status, weight, initial, observed.stripTrailingZeros(), p);
    }
}
