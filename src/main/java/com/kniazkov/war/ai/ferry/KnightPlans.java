package com.kniazkov.war.ai.ferry;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * Сопоставимые варианты с одного снимка позиции.
 * @param direct путешествие на исходном носителе без дополнительных встреч
 * @param relay смена носителя без предварительного раунда
 * @param prepared переброска после самостоятельных выходов транспорта
 */
public record KnightPlans(Optional<KnightSchedule> direct, Optional<KnightSchedule> relay,
                          Optional<KnightSchedule> prepared) {
    /** {@return наиболее своевременное расписание с учётом возможности атаки} */
    public Optional<KnightSchedule> best() {
        return Stream.of(direct, relay, prepared).flatMap(Optional::stream).min(KnightSchedule.ORDER);
    }

    static KnightPlans empty() {
        return new KnightPlans(Optional.empty(), Optional.empty(), Optional.empty());
    }
}
