package com.kniazkov.war.ui.orders;

import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.view.OrderView;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionStage;

/** Панель действующих заданий игрока. */
@FunctionalInterface
public interface OrdersPanel {
    /**
     * Заменяет список и действие кнопки отмены вместе. Без действия панель отключает кнопку.
     * @param orders задания в порядке назначения, пустой список очищает панель
     * @param cancel отмена задания, отсутствует при пустом списке или пока сторона не отдаёт приказы
     */
    void showOrders(List<OrderView> orders, Optional<CancelAction> cancel);

    /** Действие для строки показанного списка с ключом той же позиции. */
    @FunctionalInterface
    interface CancelAction {
        /**
         * Отправляет отмену через общий приёмник экрана. Причины игровых отказов показывает приёмник.
         * @param selected задание из показанного списка
         * @return ожидание ответа, при блокировке завершается с {@link java.util.concurrent.CancellationException}
         */
        CompletionStage<CommandResult> cancel(OrderView selected);
    }
}
