package com.kniazkov.war.ai.response;

import com.kniazkov.war.ai.habit.HabitWeights;
import com.kniazkov.war.ai.pass.Pass;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** P15: уточняет исходный прогноз P14 только открытыми наблюдениями за этим соперником. */
public enum HabitResponsePass implements Pass<HabitResponseQuery, ResponseForecast> {
    /** Одна и та же история не применяется дважды к уже уточнённому p. */
    INSTANCE;

    @Override
    public ResponseForecast analyze(HabitResponseQuery query) {
        var initial = query.initial();
        var included = initial.included();
        var observed = new HashMap<ResponsePlan, BigDecimal>();
        var events = query.habits().weights().entrySet().stream()
                .filter(entry -> entry.getKey().opponent() == initial.actor())
                .sorted(Comparator.comparing(
                        (Map.Entry<HabitWeights.Decision, Double> entry) -> entry.getKey().action())
                        .thenComparing(entry -> entry.getKey().context())).toList();
        for (var event : events) {
            var key = event.getKey();
            distribute(included, new HabitPattern(key.action(), key.context()), event.getValue(), observed);
        }
        var total = included.stream().map(option -> observed.getOrDefault(option.candidate().plan(), BigDecimal.ZERO))
                .reduce(ProbabilityMath.PRIOR, ProbabilityMath::add);
        return new ResponseForecast(initial.actor(), initial.options().stream().map(option ->
                option.refine(observed.getOrDefault(option.candidate().plan(), BigDecimal.ZERO), total)).toList());
    }

    private static void distribute(List<ResponseOption> included, HabitPattern pattern, double count,
                                   Map<ResponsePlan, BigDecimal> weights) {
        if (!Double.isFinite(count) || count < 0) {
            throw new IllegalArgumentException("Недопустимый вес наблюдения");
        }
        var choices = included.stream().filter(option -> option.candidate().habits().contains(pattern)).toList();
        var sum = choices.stream().map(ResponseOption::initial).reduce(BigDecimal.ZERO, ProbabilityMath::add);
        if (sum.signum() == 0 || count == 0) {
            return;
        }
        for (var option : choices) {
            // P02 не различает конкретные цели. Делим один вес между подходящими ответами
            // пропорционально q; нельзя приписывать одно наблюдение каждой цели целиком.
            var weight = ProbabilityMath.divide(option.initial().multiply(BigDecimal.valueOf(count)), sum);
            weights.merge(option.candidate().plan(), weight, ProbabilityMath::add);
        }
    }
}
