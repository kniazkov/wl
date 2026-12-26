package com.kniazkov.war.ai.composition;

import com.kniazkov.war.ai.response.ResponseProposal;

/**
 * Состоявшееся действие в конкретной условной ветви и его результат.
 * @param proposal каноническая запись исполненного действия
 * @param after общая расстановка и ресурсы после исполнения
 */
public record ExecutedAction(ResponseProposal proposal, ActionContext after) {
}
