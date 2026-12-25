package com.kniazkov.war.ai.ferry;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

/**
 * Сопоставленные варианты P07 для заданного состава.
 * @param direct путь без смены транспорта
 * @param sea путь с корабельной перевозкой
 * @param knight путь с переносом рыцаря между носителями
 */
public record AssaultPlans(Optional<AssaultPlan> direct, Optional<AssaultPlan> sea, Optional<AssaultPlan> knight) {
    /** {@return наиболее ранний допустимый штурм, если есть путь} */
    public Optional<AssaultPlan> best() {
        return Stream.of(direct, sea, knight).flatMap(Optional::stream).min(AssaultPlan.ORDER);
    }

    /** {@return число раундов до штурма или отсутствие пути (бесконечный срок)} */
    public OptionalInt time() {
        return best().map(plan -> OptionalInt.of(plan.round())).orElseGet(OptionalInt::empty);
    }

    static AssaultPlans empty() {
        return new AssaultPlans(Optional.empty(), Optional.empty(), Optional.empty());
    }
}
