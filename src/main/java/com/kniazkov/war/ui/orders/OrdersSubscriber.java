package com.kniazkov.war.ui.orders;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.command.request.CommandSink;
import com.kniazkov.war.core.view.PlayerPosition;
import java.util.Objects;
import java.util.function.Consumer;

/** Обновляет панель приказов в потоке интерфейса при получении позиции игрока. */
public final class OrdersSubscriber implements Consumer<PlayerPosition> {
    private final OrdersPanel panel;
    private final CommandSink commands;

    /**
     * Подключает действия панели к приёмнику команд её владельца.
     * @param panel панель приказов
     * @param commands приёмник команд игрока
     */
    public OrdersSubscriber(OrdersPanel panel, CommandSink commands) {
        this.panel = Objects.requireNonNull(panel, "panel");
        this.commands = Objects.requireNonNull(commands, "commands");
    }

    @Override
    public void accept(PlayerPosition position) {
        var orders = position.inspection().ownOrders();
        var key = position.key();
        panel.showOrders(orders, selected -> {
            var command = new CancelOrder(selected.order().members());
            return commands.submit(new CommandRequest(key, command));
        });
    }
}
