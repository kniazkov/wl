package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.map.Cell;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Взаимоисключающий ответ одного соперника, с сохранением порядка шагов.
 * @param steps подготовленная последовательность действий; пустая означает отказ от новой операции
 */
public record ResponsePlan(List<ResponseStep> steps) {
    /** Отказ от новой операции; обязательные последствия учитываются в её исходах. */
    public static final ResponsePlan NONE = new ResponsePlan(List.of());

    /** Порядок целых ответов при равных оценках. */
    public static final Comparator<ResponsePlan> ORDER = (first, second) ->
            Lexicographic.compare(first.steps(), second.steps(), ResponseStep.ORDER);

    /** Фиксирует порядок действий, поскольку от него могут зависеть последствия. */
    public ResponsePlan {
        steps = List.copyOf(steps);
    }

    /** {@return основная цель ответа, если есть новая операция} */
    public Optional<Cell> target() {
        return steps.stream().findFirst().map(ResponseStep::target);
    }
}
