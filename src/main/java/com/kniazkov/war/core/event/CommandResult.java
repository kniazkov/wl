package com.kniazkov.war.core.event;

import java.util.Objects;

/**
 * Результат команды для человека или ИИ. Полная позиция партии остаётся в ядре.
 * Отказ и успешное действие без изменений различаются даже при одной и той же позиции.
 */
public sealed interface CommandResult {
    /** {@return нужно ли сохранить новую позицию, сменить её версию и обновить расчёты ИИ} */
    default boolean changed() {
        return this == Applied.INSTANCE;
    }

    /** Команда исполнена и изменила позицию. */
    enum Applied implements CommandResult {
        /** Общий результат для всех изменивших позицию команд. */
        INSTANCE
    }

    /** Команда допустима, но требуемое состояние уже достигнуто. */
    enum Unchanged implements CommandResult {
        /** Общий результат для всех успешных команд без изменений. */
        INSTANCE
    }

    /**
     * Ядро или сеанс отклонили команду до изменения позиции.
     * @param reason причина, доступная отправителю команды
     */
    record Rejected(RejectionReason reason) implements CommandResult {
        /**
         * Проверяет наличие причины отказа.
         * @throws NullPointerException если причина отсутствует
         */
        public Rejected {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
