package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Успешное небоевое прибытие по правилам P03–P07.
 * @param round раунд прибытия относительно первого доступного хода владельца
 * @param steps расписание обычных приказов
 * @param arrived все фактически прибывшие в место назначения, в том числе сопровождающие летуны
 * @param carriers задействованные носители
 */
public record ArrivalPlan(int round, List<AssaultStep> steps, Set<UnitId> arrived, Set<UnitId> carriers) {
    static final Comparator<ArrivalPlan> ORDER = Comparator.comparingInt(ArrivalPlan::round)
            .thenComparingInt(plan -> plan.carriers().size()).thenComparingInt(plan -> plan.steps().size())
            .thenComparing(ArrivalPlan::orderKey);

    private String orderKey() {
        return steps.stream().map(step -> step.round() + ":" + step.from() + ":" + step.to() + ":"
                + step.action() + ":" + step.members().stream().sorted().toList() + ":"
                + step.after().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList())
                .collect(Collectors.joining(";")) + ":" + carriers.stream().sorted().toList();
    }

    /** Фиксирует точный состав, путь и ресурсы. */
    public ArrivalPlan {
        steps = List.copyOf(steps);
        arrived = Set.copyOf(arrived);
        carriers = Set.copyOf(carriers);
    }
}
