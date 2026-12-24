package com.kniazkov.war.ui.orders;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.ui.input.PlayerInput;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/** Обновляет панель приказов в потоке интерфейса при получении позиции игрока. */
public final class OrdersSubscriber implements Consumer<PlayerPosition> {
    private final OrdersPanel panel;
    private final PlayerInput input;

    /**
     * Подключает панель к общему приёмнику игровых действий экрана.
     * @param panel панель приказов
     * @param input ввод команд человека
     */
    public OrdersSubscriber(OrdersPanel panel, PlayerInput input) {
        this.panel = Objects.requireNonNull(panel, "panel");
        this.input = Objects.requireNonNull(input, "input");
    }

    @Override
    public void accept(PlayerPosition position) {
        var orders = position.inspection().ownOrders();
        if (!position.canIssueOrders() || orders.isEmpty()) {
            panel.showOrders(orders, Optional.empty());
            return;
        }
        var key = position.key();
        panel.showOrders(orders, Optional.of(selected -> {
            var command = new CancelOrder(selected.order().members());
            return input.submit(new CommandRequest(key, command));
        }));
    }
}
