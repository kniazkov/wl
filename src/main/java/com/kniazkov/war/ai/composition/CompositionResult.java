package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.response.ResponseProposal;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Проверенный составной ответ, либо объяснимое отсутствие совместного выполнения.
 * @param status установленная доступность совместного ответа
 * @param branches условные траектории, включая остановившиеся
 * @param proposal канонический ответ только если хотя бы одна траектория действительно исполняет весь список
 */
public record CompositionResult(ActionStatus status, List<CompositeBranch> branches,
                                Optional<ResponseProposal> proposal) {
    /** Проверяет полную массу и согласованность результата. */
    public CompositionResult {
        branches = List.copyOf(branches);
        if (branches.stream().map(CompositeBranch::probability).reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(BigDecimal.ONE) != 0 || (status == ActionStatus.AVAILABLE) != proposal.isPresent()) {
            throw new IllegalArgumentException("Несогласованный совместный ответ");
        }
    }
}
