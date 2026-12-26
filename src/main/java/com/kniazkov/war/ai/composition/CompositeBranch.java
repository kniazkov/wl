package com.kniazkov.war.ai.composition;

import java.math.BigDecimal;
import java.util.List;

/**
 * Одна условная траектория исполнения совместимого ответа.
 * @param context положение после последнего совершённого действия
 * @param probability масса траектории
 * @param executed фактически совершённые действия, с их условиями
 * @param stop причина остановки этой траектории
 */
public record CompositeBranch(ActionContext context, BigDecimal probability, List<ExecutedAction> executed,
                              Stop stop) {
    /** Фиксирует условную траекторию, включая неисполненные из-за ограничений действия. */
    public CompositeBranch {
        executed = List.copyOf(executed);
        probability = probability.stripTrailingZeros();
    }

    /** Причина прекращения последовательности. */
    public enum Stop {
        /** Список ещё можно продолжать или он полностью завершён. */
        NONE,
        /** Партия завершилась для отвечающего. */
        TERMINAL,
        /** Следующее действие не проходит известное ограничение. */
        IMPOSSIBLE,
        /** Доступность следующего действия не доказана. */
        UNKNOWN
    }
}
