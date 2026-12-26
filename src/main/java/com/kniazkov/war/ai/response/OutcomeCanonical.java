package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Сливает одинаковые исходы до оценки, сохраняя их суммарную вероятность. */
final class OutcomeCanonical {
    private static final BigDecimal TOLERANCE = new BigDecimal("1e-25");
    private static final Comparator<ResponseOutcome> ORDER = Comparator.comparing(ResponseOutcome::end)
            .thenComparing(OutcomeCanonical::compareChanges);

    private OutcomeCanonical() {
    }

    static List<ResponseOutcome> of(List<ResponseOutcome> branches) {
        var probabilities = new HashMap<Key, BigDecimal>();
        for (var branch : branches) {
            if (branch.probability().signum() > 0) {
                probabilities.merge(new Key(branch.changes(), branch.end()), branch.probability(), BigDecimal::add);
            }
        }
        var total = probabilities.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() == 0 || total.subtract(BigDecimal.ONE).abs().compareTo(TOLERANCE) > 0) {
            throw new IllegalArgumentException("Исходы ответа не образуют распределение");
        }
        // P10 может передать округлённое десятичное распределение. Нормируем один раз.
        return probabilities.entrySet().stream().map(entry -> new ResponseOutcome(
                total.compareTo(BigDecimal.ONE) == 0 ? entry.getValue()
                        : entry.getValue().divide(total, ProbabilityMath.PRECISION), entry.getKey().changes(),
                entry.getKey().end())).sorted(ORDER).toList();
    }

    private static int compareChanges(ResponseOutcome first, ResponseOutcome second) {
        for (var side : Side.values()) {
            int compare = Double.compare(first.change(side), second.change(side));
            if (compare != 0) {
                return compare;
            }
        }
        return 0;
    }

    private record Key(Map<Side, Double> changes, ResponseOutcome.End end) {
    }
}
