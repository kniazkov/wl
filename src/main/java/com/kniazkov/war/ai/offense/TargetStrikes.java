package com.kniazkov.war.ai.offense;

import java.util.List;

/**
 * Результат поиска для одной открытой цели.
 * @param target цель
 * @param attempts реально проверенные составы
 * @param omitted не проверенные составы, включая отсечённые структурным каталогом
 */
public record TargetStrikes(OffensiveTarget target, List<StrikeAttempt> attempts, long omitted) {
    /** Фиксирует отчёт отдельно от нормированных ответов. */
    public TargetStrikes {
        attempts = List.copyOf(attempts);
        if (omitted < 0 || attempts.stream().anyMatch(item -> !item.action().target().equals(target.cell()))) {
            throw new IllegalArgumentException("Несогласованный отчёт по цели");
        }
    }

    /**
     * Подсчитывает варианты без объединения неизвестных и невозможных.
     * @param status интересующий статус
     * @return число таких вариантов
     */
    public long count(StrikeStatus status) {
        return status == StrikeStatus.OMITTED ? omitted
                : attempts.stream().filter(item -> item.status() == status).count();
    }
}
