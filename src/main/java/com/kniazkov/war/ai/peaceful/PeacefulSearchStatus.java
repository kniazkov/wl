package com.kniazkov.war.ai.peaceful;

/** Раздельные состояния перебора небоевых предложений P14. */
public enum PeacefulSearchStatus {
    /** Точный переход подтверждён. */
    AVAILABLE,
    /** Дескриптор не соответствует текущей расстановке. */
    STALE,
    /** Нарушено известное ограничение. */
    IMPOSSIBLE,
    /** Путь не подтверждён имеющимися сведениями. */
    UNKNOWN,
    /** Вариант не проверялся из-за ограничения перебора. */
    OMITTED;

    static PeacefulSearchStatus from(PeacefulEvaluation.Status status) {
        return switch (status) {
            case AVAILABLE -> AVAILABLE;
            case STALE -> STALE;
            case IMPOSSIBLE -> IMPOSSIBLE;
            case UNKNOWN -> UNKNOWN;
        };
    }
}
