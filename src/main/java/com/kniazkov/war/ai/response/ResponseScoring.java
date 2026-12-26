package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Оценки g, x, M и R для одного хода по общей базе, без P30–P38. */
final class ResponseScoring {
    private final Side actor;
    private final Set<Side> others;
    private final double scale;
    private final BigDecimal baseline;

    ResponseScoring(ResponseQuery query, ResponseEvaluation refusal) {
        actor = query.actor();
        others = EnumSet.copyOf(query.active());
        others.remove(actor);
        scale = Math.max(50, query.strength());
        if (!Double.isFinite(2 * scale)) {
            throw new IllegalArgumentException("Недопустимый масштаб оценки");
        }
        if (refusal instanceof ResponseEvaluation.Outcomes outcomes) {
            baseline = outcomes.branches().stream().map(branch -> weighted(branch.probability(), material(branch)))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        } else {
            baseline = BigDecimal.ZERO;
            requireControl(query);
        }
    }

    private static void requireControl(ResponseQuery query) {
        if (query.proposals().stream().anyMatch(proposal ->
                proposal.evaluation() instanceof ResponseEvaluation.Outcomes)) {
            throw new IllegalArgumentException("Для распределений исходов нужна общая база без операции");
        }
    }

    ResponseScore score(ResponseEvaluation value) {
        if (value instanceof ResponseEvaluation.Scored scored) {
            return new ResponseScore(scored.score(), 0);
        }
        var outcomes = ((ResponseEvaluation.Outcomes) value).branches();
        var scores = outcomes.stream().map(branch -> new Point(branch.probability(), outcome(branch))).toList();
        var mean = average(scores);
        var shortage = scores.stream().map(point -> weighted(point.probability(),
                        mean.subtract(point.value()).max(BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResponseScore(mean.doubleValue(), shortage.doubleValue());
    }

    private BigDecimal outcome(ResponseOutcome branch) {
        var g = material(branch).subtract(baseline);
        return switch (branch.end()) {
            case WINS -> BigDecimal.valueOf(2 * scale);
            case LOSES -> BigDecimal.valueOf(-2 * scale);
            case CONTINUES -> continuing(g);
        };
    }

    private BigDecimal continuing(BigDecimal gain) {
        var bound = BigDecimal.valueOf(scale);
        if (gain.abs().compareTo(bound) <= 0) {
            return gain;
        }
        // При продолжении игры результат строго между победой и поражением.
        return bound.add(bound).subtract(bound.multiply(bound).divide(gain.abs(), ProbabilityMath.PRECISION))
                .multiply(BigDecimal.valueOf(gain.signum()));
    }

    private BigDecimal material(ResponseOutcome branch) {
        if (!others.containsAll(branch.changes().keySet().stream().filter(side -> side != actor).toList())) {
            throw new IllegalArgumentException("Изменение активов стороны вне исходной позиции");
        }
        // Линейная форма: E(a_s - Σa_j) = b_s - Σb_j. Общая база вычисляется один раз.
        var result = BigDecimal.valueOf(branch.change(actor));
        for (var other : others) {
            result = result.subtract(BigDecimal.valueOf(branch.change(other)));
        }
        return result;
    }

    private static BigDecimal average(List<Point> scores) {
        return scores.stream().map(point -> weighted(point.probability(), point.value()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal weighted(BigDecimal probability, BigDecimal value) {
        return probability.multiply(value, ProbabilityMath.PRECISION);
    }

    private record Point(BigDecimal probability, BigDecimal value) {
    }
}
