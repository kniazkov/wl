package com.kniazkov.war.session;

import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.ui.orders.OrdersPanel;
import com.kniazkov.war.ui.orders.OrdersSubscriber;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Обработка щелчка по приказу из конкретной версии списка в панели игрока. */
@Timeout(10)
final class OrdersSubscriberTest {
    @Test
    void cancellationUsesThePositionThatSuppliedTheDisplayedList() throws Exception {
        var tasks = new LinkedBlockingQueue<Runnable>();
        var displays = new LinkedBlockingQueue<Display>();
        OrdersPanel panel = (orders, cancel) -> displays.add(new Display(orders, cancel));
        var game = SessionScenario.orders(Side.RED);
        try (var queue = new CommandQueue(game, snapshot -> { }, error -> fail(error.cause()))) {
            var subscriber = new OrdersSubscriber(panel, queue.commands(Side.RED));
            var positions = queue.positions(Side.RED);
            try (var subscription = positions.subscribe(tasks::add, subscriber)) {
                tasks.take().run();
                var initial = displays.take();
                assertEquals(2, initial.orders().size());
                var remaining = initial.orders().getLast();
                assertSame(CommandResult.Applied.INSTANCE, initial.cancel(initial.orders().getFirst()));
                tasks.take().run();
                var updated = displays.take();
                assertEquals(List.of(remaining), updated.orders());
                assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION),
                        initial.cancel(remaining));
                assertSame(CommandResult.Applied.INSTANCE, updated.cancel(updated.orders().getFirst()));
                tasks.take().run();
                assertTrue(displays.take().orders().isEmpty());
                assertEquals(2, queue.current().revision());
            }
        }
    }

    /** Список и действие, полученные панелью при одном обновлении. */
    private record Display(List<OrderView> orders, Function<OrderView, CompletionStage<CommandResult>> action) {
        CommandResult cancel(OrderView order) throws Exception {
            return action.apply(order).toCompletableFuture().get();
        }
    }
}
