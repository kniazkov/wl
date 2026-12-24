package com.kniazkov.war.core.command;

/** Завершает ход отправителя, сохраняя незавершённые задания его отрядов. */
public enum EndTurn implements Command {
    /** Сторону и версию позиции задаёт запрос, дополнительных параметров нет. */
    INSTANCE
}
