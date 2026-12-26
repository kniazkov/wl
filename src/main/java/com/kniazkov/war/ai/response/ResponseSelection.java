package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Выбор конечного набора до назначения вероятностей, с разнообразием и обязательными целями. */
final class ResponseSelection {
    private static final int LIMIT = 3;
    private static final Comparator<ResponseOption> ORDER = Comparator
            .comparingDouble((ResponseOption option) -> option.score().orElseThrow().value()).reversed()
            .thenComparing(option -> option.candidate().plan(), ResponsePlan.ORDER);

    private ResponseSelection() {
    }

    static Set<ResponsePlan> select(List<ResponseOption> options, ResponseQuery.Mode mode) {
        var ranked = options.stream().filter(option -> option.score().isPresent()).sorted(ORDER).toList();
        if (mode == ResponseQuery.Mode.COMPLETE) {
            return Set.copyOf(ranked.stream().map(option -> option.candidate().plan()).toList());
        }
        var selected = ordinary(ranked);
        // Каждая обязательная цель получает свой лучший допустимый ответ, даже сверх лимита.
        var required = new HashSet<Cell>();
        for (var option : ranked) {
            for (var cell : option.candidate().requiredTargets()) {
                if (required.add(cell)) {
                    selected.add(option.candidate().plan());
                }
            }
        }
        return Set.copyOf(selected);
    }

    private static Set<ResponsePlan> ordinary(List<ResponseOption> ranked) {
        var selected = new HashSet<ResponsePlan>();
        var goals = new HashSet<Cell>();
        selected.add(ResponsePlan.NONE);
        for (var option : ranked) {
            var plan = option.candidate().plan();
            if (selected.size() < LIMIT && plan.target().filter(goals::add).isPresent()) {
                selected.add(plan);
            }
        }
        for (var option : ranked) {
            if (selected.size() < LIMIT) {
                selected.add(option.candidate().plan());
            }
        }
        return selected;
    }
}
