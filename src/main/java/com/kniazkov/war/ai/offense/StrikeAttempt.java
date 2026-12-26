package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.StrikeAction;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.Optional;

/**
 * Проверка отдельного структурного варианта.
 * @param group исходный состав
 * @param action дескриптор для повторной оценки в совместном ответе
 * @param status установленная доступность
 * @param proposal проверенные последствия, только у доступного ответа
 */
public record StrikeAttempt(OffensiveGroup group, StrikeAction action, StrikeStatus status,
                            Optional<ResponseProposal> proposal) {
    /** Проверяет согласованность результата. Отсечения хранятся отдельно в отчёте по цели. */
    public StrikeAttempt {
        if ((status == StrikeStatus.AVAILABLE) != proposal.isPresent() || status == StrikeStatus.OMITTED
                || !group.members().equals(action.members())) {
            throw new IllegalArgumentException("Несогласованная проверка удара");
        }
    }
}
