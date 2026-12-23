package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.economy.PayrollLoss;
import java.util.List;
import java.util.Objects;

/**
 * Результат одной выплаты. Позиция и потери сохраняются вместе до показа сводки.
 *
 * @param state состояние после расчётов и проверки права заказывать войска
 * @param losses дезертиры и погибшие в порядке выбытия, без потерь прошлых раундов
 */
public record PayrollResult(WorldState state, List<PayrollLoss> losses) {
    /** Фиксирует список потерь для повторного показа без нового розыгрыша. */
    public PayrollResult {
        Objects.requireNonNull(state, "state");
        losses = List.copyOf(losses);
    }
}
