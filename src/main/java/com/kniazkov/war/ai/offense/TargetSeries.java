package com.kniazkov.war.ai.offense;

import java.math.BigInteger;
import java.util.List;

/**
 * Проверенные и пропущенные серии одной цели.
 * @param target цель
 * @param attempts проверенные расписания
 * @param omitted число непроверенных расписаний в пределах длины перебора
 * @param longerOmitted более длинные расписания не проверены, хотя запас очков не исключает их
 */
public record TargetSeries(OffensiveTarget target, List<SeriesAttempt> attempts, BigInteger omitted,
                           boolean longerOmitted) {
    /** Фиксирует неизменяемый отчёт. */
    public TargetSeries {
        attempts = List.copyOf(attempts);
        if (omitted.signum() < 0 || attempts.stream().anyMatch(item -> !item.action().target().equals(target.cell()))
                || attempts.stream().map(SeriesAttempt::action).distinct().count() != attempts.size()) {
            throw new IllegalArgumentException("Несогласованный отчёт по сериям");
        }
    }

    /**
     * Подсчитывает статусы без подмены ограничения поиска недоступностью.
     * @param status интересующий статус
     * @return число расписаний в пределах выбранной длины
     */
    public BigInteger count(StrikeStatus status) {
        return status == StrikeStatus.OMITTED ? omitted
                : BigInteger.valueOf(attempts.stream().filter(item -> item.status() == status).count());
    }
}
