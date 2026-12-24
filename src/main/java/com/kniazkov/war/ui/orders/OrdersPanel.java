package com.kniazkov.war.ui.orders;

import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.view.OrderView;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

/** Панель действующих заданий игрока. */
@FunctionalInterface
public interface OrdersPanel {
    /**
     * Заменяет список и действие кнопки отмены вместе. Отмена доступна для строки этого списка.
     * Повторное нажатие во время блокировки завершается с {@link java.util.concurrent.CancellationException}
     * без сообщения игроку. Причины игровых отказов показывает общий обработчик команд.
     * @param orders задания в порядке назначения, пустой список очищает панель
     * @param cancel отправка команды отмены выбранного задания с ключом показанной позиции
     */
    void showOrders(List<OrderView> orders, Function<OrderView, CompletionStage<CommandResult>> cancel);
}
