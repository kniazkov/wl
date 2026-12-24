package com.kniazkov.war.core.command;

/** Ответ на текущее предложение найма или сообщение о прибытии. */
public enum RecruitmentCommand implements Command {
    /** Оплатить предложенный наём. */
    ACCEPT,
    /** Отказаться от предложения. */
    DECLINE,
    /** Закрыть список прибывших. */
    CLOSE_ARRIVALS
}
