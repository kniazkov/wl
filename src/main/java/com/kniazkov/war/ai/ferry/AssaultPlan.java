package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Воспроизводимый путь до первой возможной законной атаки.
 * @param round срок штурма от момента отсчёта
 * @param approach место атаки у стены
 * @param steps исполненные по порядку этапы, включая последнее действие
 * @param carriers использованные для доставки носители
 */
public record AssaultPlan(int round, Cell approach, List<AssaultStep> steps, Set<UnitId> carriers) {
    static final Comparator<AssaultPlan> ORDER = Comparator.comparingInt(AssaultPlan::round)
            .thenComparingInt(plan -> plan.carriers().size()).thenComparingInt(plan -> plan.steps().size());

    /** Сохраняет расписание, не предполагая исход боя. */
    public AssaultPlan {
        steps = List.copyOf(steps);
        carriers = Set.copyOf(carriers);
    }
}
