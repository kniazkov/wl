package com.kniazkov.war.ai.strength;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Объяснение одного вклада в суммарную наступательную силу.
 * @param fighter исходные сведения о бойце и все рассматривавшиеся сроки
 * @param nearest выбранная достижимая цель, пустое значение если пути нет
 * @param value личная сила после применения временного веса
 */
public record FighterContribution(FighterTiming fighter, Optional<TargetTiming> nearest, double value) {
    /** {@return срок выбранного штурма или отсутствие пути} */
    public OptionalInt time() {
        return nearest.map(TargetTiming::round).orElseGet(OptionalInt::empty);
    }
}
