package com.kniazkov.war.ai.move;

import com.kniazkov.war.ai.approach.ApproachStep;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.ai.strength.FighterRef;
import java.util.List;
import java.util.Set;

/**
 * Полностью проверенное перемещение и условные последствия.
 * @param position положение после всех шагов
 * @param steps неизменяемое расписание обычных приказов
 * @param resources участники и задействованные носители
 */
public record PresumedMove(PresumedPosition position, List<ApproachStep> steps, Set<FighterRef> resources) {
    /** Фиксирует ещё не выполненное в настоящей партии расписание. */
    public PresumedMove {
        steps = List.copyOf(steps);
        resources = Set.copyOf(resources);
        if (steps.isEmpty() || resources.isEmpty()) {
            throw new IllegalArgumentException("Пустое перемещение");
        }
    }
}
