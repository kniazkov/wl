package com.kniazkov.war.core.command;

/** Решение человека при получении сообщения или завершении партии. */
public enum GameCommand implements Command {
    /** Закрыть первое сообщение о выпуске. */
    CLOSE_PRODUCTION_NOTICE,
    /** Закрыть сводку потерь. */
    CLOSE_DESERTION_NOTICE,
    /** Остаться наблюдателем после выбытия. */
    OBSERVE,
    /** Закрыть сообщение о полученной награде. */
    CLOSE_REWARD,
    /** Завершить партию после выбытия, объявления победителя или во время наблюдения. */
    FINISH
}
