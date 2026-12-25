package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Вариант переброски в неизменной обстановке.
 * @param steps обычные действия по порядку
 * @param arrivalRound раунд достижения цели, включая оплату последнего действия
 * @param attackReady может ли прибывший состав атаковать без ожидания
 * @param carriers использованные носители
 */
public record KnightSchedule(List<KnightStep> steps, int arrivalRound, boolean attackReady, Set<UnitId> carriers) {
    static final Comparator<KnightSchedule> ORDER = Comparator.comparingInt(KnightSchedule::arrivalRound)
            .thenComparing(schedule -> !schedule.attackReady())
            .thenComparingInt(schedule -> schedule.carriers().size())
            .thenComparingInt(schedule -> schedule.steps().size())
            .thenComparingInt(KnightSchedule::preparationDistance);

    /** Сохраняет неизменяемое расписание. */
    public KnightSchedule {
        steps = List.copyOf(steps);
        carriers = Set.copyOf(carriers);
    }

    /** При равных сроках не отправляем свободный транспорт в длинный ненужный обход. */
    int preparationDistance() {
        return steps.stream().filter(KnightStep::preparation).mapToInt(step -> step.path().size()).sum();
    }

    /** {@return ближайшее действие текущего раунда, если ожидание не требуется} */
    public Optional<KnightStep> next() {
        return steps.stream().findFirst().filter(step -> step.round() == 0);
    }
}
