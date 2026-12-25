package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Выбирает набор улучшений на общую казну. На каждый замок можно взять не более одного графика. */
final class Construction {
    private static final Comparator<Plan> ORDER = Comparator.comparingDouble(Plan::gain)
            .thenComparingInt(plan -> -plan.cost().total()).thenComparingInt(plan -> -plan.cost().now());
    private final Campaign campaign;
    private Map<Cost, Plan> plans = new LinkedHashMap<>();

    Construction(Campaign campaign) {
        this.campaign = campaign;
        var empty = new Cost(0, 0);
        plans.put(empty, new Plan(empty, 0, Optional.empty()));
    }

    void consider(Cell town, List<Offer> offers) {
        var next = new LinkedHashMap<>(plans);
        for (var offer : offers) {
            for (var plan : plans.values()) {
                var cost = new Cost(plan.cost().now() + offer.now(), plan.cost().total() + offer.total());
                if (campaign.permits(cost.now(), cost.total())) {
                    var first = plan.first();
                    if (first.isEmpty() && offer.now() > 0) {
                        first = Optional.of(town);
                    }
                    var combined = new Plan(cost, plan.gain() + offer.gain(), first);
                    next.merge(cost, combined, (a, b) -> ORDER.compare(a, b) >= 0 ? a : b);
                }
            }
        }
        plans = next;
    }

    Optional<Cell> first() {
        return plans.values().stream().max(ORDER).flatMap(Plan::first);
    }

    record Offer(int now, int total, double gain) {
    }

    private record Plan(Cost cost, double gain, Optional<Cell> first) {
    }

    private record Cost(int now, int total) {
    }
}
