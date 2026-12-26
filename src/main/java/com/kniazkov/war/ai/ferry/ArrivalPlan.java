package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Успешное перемещение в гарнизон по правилам P03–P07.
 * @param round раунд прибытия относительно первого доступного хода владельца
 * @param steps расписание обычных приказов
 * @param arrived все фактически прибывшие в замок, в том числе сопровождающие летуны
 * @param carriers задействованные носители
 */
public record ArrivalPlan(int round, List<AssaultStep> steps, Set<UnitId> arrived, Set<UnitId> carriers) {
    static final Comparator<ArrivalPlan> ORDER = Comparator.comparingInt(ArrivalPlan::round)
            .thenComparingInt(plan -> plan.carriers().size()).thenComparingInt(plan -> plan.steps().size());

    /** Фиксирует точный состав, путь и ресурсы. */
    public ArrivalPlan {
        steps = List.copyOf(steps);
        arrived = Set.copyOf(arrived);
        carriers = Set.copyOf(carriers);
    }
}
