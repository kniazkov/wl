package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.pass.Pass;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Ядро P14: оценка и начальное распределение для конечного подготовленного набора ответов. */
public enum InitialResponsePass implements Pass<ResponseQuery, ResponseForecast> {
    /** Неизменяемый чистый проход глубины один. */
    INSTANCE;

    @Override
    public ResponseForecast analyze(ResponseQuery query) {
        var candidates = canonical(query);
        var refusal = candidates.get(ResponsePlan.NONE);
        var scoring = new ResponseScoring(query, refusal == null ? null : refusal.evaluation());
        var options = candidates.values().stream()
                .sorted((first, second) -> ResponsePlan.ORDER.compare(first.plan(), second.plan()))
                .map(candidate -> evaluate(candidate, scoring)).toList();
        var selected = ResponseSelection.select(options, query.mode());
        var included = options.stream().filter(option -> selected.contains(option.candidate().plan())).toList();
        var weights = weights(included);
        var total = included.stream().map(option -> weights.get(option.candidate().plan()))
                .reduce(BigDecimal.ZERO, ProbabilityMath::add);
        return new ResponseForecast(query.actor(), options.stream().map(option -> {
            var weight = weights.get(option.candidate().plan());
            return weight == null ? option : option.include(weight, ProbabilityMath.divide(weight, total));
        }).toList());
    }

    private static Map<ResponsePlan, ResponseCandidate> canonical(ResponseQuery query) {
        var results = new HashMap<ResponsePlan, ResponseCandidate>();
        var names = new HashMap<String, ResponsePlan>();
        for (var proposal : query.proposals()) {
            var previous = names.putIfAbsent(proposal.key(), proposal.plan());
            if (previous != null && !previous.equals(proposal.plan())) {
                throw new IllegalArgumentException("Один ключ относится к разным ответам");
            }
            results.merge(proposal.plan(), ResponseCandidate.of(proposal), ResponseCandidate::merge);
        }
        return results;
    }

    private static ResponseOption evaluate(ResponseCandidate candidate, ResponseScoring scoring) {
        var score = candidate.evaluation() instanceof ResponseEvaluation.Impossible
                ? Optional.<ResponseScore>empty() : Optional.of(scoring.score(candidate.evaluation()));
        return ResponseOption.excluded(candidate, score);
    }

    private static Map<ResponsePlan, BigDecimal> weights(List<ResponseOption> included) {
        var best = included.stream().mapToDouble(option -> option.score().orElseThrow().value())
                .max().orElseThrow();
        var weights = new HashMap<ResponsePlan, BigDecimal>();
        for (var option : included) {
            weights.put(option.candidate().plan(), ProbabilityMath.weight(option.score().orElseThrow().value(), best));
        }
        return weights;
    }
}
