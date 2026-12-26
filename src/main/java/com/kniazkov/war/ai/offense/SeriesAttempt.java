package com.kniazkov.war.ai.offense;

import com.kniazkov.war.ai.composition.SeriesAction;
import com.kniazkov.war.ai.response.ResponseProposal;
import java.util.Optional;

/**
 * Проверенный порядок попыток нападения на одну цель.
 * @param action расписание условных ударов
 * @param status доступность
 * @param proposal каноническое предложение при наличии настоящей серии
 */
public record SeriesAttempt(SeriesAction action, StrikeStatus status, Optional<ResponseProposal> proposal) {
    /** Отсечённые расписания учитываются счётчиком в отчёте. */
    public SeriesAttempt {
        if ((status == StrikeStatus.AVAILABLE) != proposal.isPresent() || status == StrikeStatus.OMITTED
                || action.waves().size() < 2) {
            throw new IllegalArgumentException("Несогласованный результат серии");
        }
    }
}
