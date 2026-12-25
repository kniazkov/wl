package com.kniazkov.war.ai.ferry;

import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Альтернативы P04. Прямой рейс сохраняется даже при выборе цепочки.
 * @param direct рейс без пересадок
 * @param chain цепочка без специально отложенного отправления
 * @param prepared цепочка с предварительной расстановкой судов
 */
public record FerryPlans(Optional<FerrySchedule> direct, Optional<FerrySchedule> chain,
                         Optional<FerrySchedule> prepared) {
    /** {@return лучший исполнимый вариант; при равных сроках не расходует лишние корабли} */
    public Optional<FerrySchedule> best() {
        var order = Comparator.comparingInt(FerrySchedule::landingRound)
                .thenComparingInt(FerrySchedule::berthRound).thenComparingInt(plan -> plan.ships().size())
                .thenComparingInt(plan -> plan.steps().size());
        return Stream.of(direct, chain, prepared).flatMap(Optional::stream).min(order);
    }

    /** {@return отсутствие допустимого расписания} */
    public static FerryPlans empty() {
        return new FerryPlans(Optional.empty(), Optional.empty(), Optional.empty());
    }
}
