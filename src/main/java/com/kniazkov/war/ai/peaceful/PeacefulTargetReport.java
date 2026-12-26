package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.core.map.Cell;
import java.math.BigInteger;
import java.util.List;

/**
 * Результат по канонической цели; пропуск не является отрицательным результатом.
 * @param target место назначения
 * @param mandatory отдельная квота цели
 * @param attempts проверенные кандидаты
 * @param omitted верхняя граница непроверенных составов для перечисленных исходных мест
 */
public record PeacefulTargetReport(Cell target, boolean mandatory, List<PeacefulAttempt> attempts,
                                   BigInteger omitted) {
    /** Фиксирует результаты и проверяет их согласованность. */
    public PeacefulTargetReport {
        attempts = List.copyOf(attempts);
        if (omitted.signum() < 0 || attempts.stream().anyMatch(item -> !item.action().target().equals(target))) {
            throw new IllegalArgumentException("Несогласованный отчёт по небоевой цели");
        }
    }

    /**
     * Число проверенных результатов конкретного вида, без объединения неизвестного с невозможным.
     * @param status степень подтверждения
     * @return число таких проверок
     */
    public BigInteger count(PeacefulSearchStatus status) {
        return status == PeacefulSearchStatus.OMITTED ? omitted : BigInteger.valueOf(attempts.stream()
                .filter(item -> PeacefulSearchStatus.from(item.evaluation().status()) == status).count());
    }
}
