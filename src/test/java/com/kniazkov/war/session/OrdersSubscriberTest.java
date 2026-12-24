package com.kniazkov.war.session;

import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.session.queue.CommandQueue;
import com.kniazkov.war.ui.input.PlayerInput;
import com.kniazkov.war.ui.orders.OrdersPanel;
import com.kniazkov.war.ui.orders.OrdersSubscriber;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** Обработка щелчка по приказу из конкретной версии списка в панели игрока. */
@Timeout(10)
final class OrdersSubscriberTest {
    private final LinkedBlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<Display> displays = new LinkedBlockingQueue<>();
    private final TestControls controls = new TestControls();

    @Test
    void cancellationUsesThePositionThatSuppliedTheDisplayedList() throws Exception {
        OrdersPanel panel = (orders, cancel) -> displays.add(new Display(orders, cancel));
        var game = SessionScenario.orders(Side.RED);
        try (var queue = new CommandQueue(game, snapshot -> { }, error -> fail(error.cause()));
                var input = new PlayerInput(queue.commands(Side.RED), tasks::add, controls)) {
            input.connect(queue.positions(Side.RED), new OrdersSubscriber(panel, input));
            tasks.take().run();
            var initial = displays.take();
            assertEquals(2, initial.orders().size());
            var remaining = initial.orders().getLast();
            var first = initial.cancel(initial.orders().getFirst());
            assertTrue(controls.blocked());
            var duplicate = initial.cancel(remaining);
            assertInstanceOf(CancellationException.class,
                    duplicate.handle((result, error) -> error).toCompletableFuture().get());
            var updated = afterChange(first);
            assertEquals(List.of(remaining), updated.orders());
            assertTrue(controls.rejections().isEmpty());
            var stale = initial.cancel(remaining);
            tasks.take().run();
            assertEquals(new CommandResult.Rejected(RejectionReason.STALE_POSITION), stale.toCompletableFuture().get());
            assertEquals(List.of(RejectionReason.STALE_POSITION), controls.rejections());
            assertFalse(controls.blocked());
            var last = afterChange(updated.cancel(updated.orders().getFirst()));
            assertTrue(last.orders().isEmpty());
            assertTrue(last.action().isEmpty());
            assertEquals(2, queue.current().revision());
            assertEquals(3, controls.releases());
        }
    }

    @Test
    void handingOverTheTurnKeepsTheListButRemovesCancellation() throws Exception {
        OrdersPanel panel = (orders, cancel) -> displays.add(new Display(orders, cancel));
        var game = SessionScenario.orders(Side.RED);
        try (var queue = new CommandQueue(game, snapshot -> { }, error -> fail(error.cause()));
                var input = new PlayerInput(queue.commands(Side.RED), tasks::add, controls)) {
            input.connect(queue.positions(Side.RED), new OrdersSubscriber(panel, input));
            tasks.take().run();
            var before = displays.take();
            assertTrue(before.action().isPresent());
            var request = new CommandRequest(queue.current().key(Side.RED), EndTurn.INSTANCE);
            var after = afterChange(input.submit(request));
            assertEquals(before.orders(), after.orders());
            assertTrue(after.action().isEmpty());
            assertFalse(controls.blocked());
        }
    }

    private Display afterChange(CompletionStage<CommandResult> result) throws Exception {
        tasks.take().run();
        assertTrue(controls.blocked());
        tasks.take().run();
        assertFalse(controls.blocked());
        assertSame(CommandResult.Applied.INSTANCE, result.toCompletableFuture().get());
        return displays.take();
    }

    /** Список и действие, полученные панелью при одном обновлении. */
    private record Display(List<OrderView> orders, Optional<OrdersPanel.CancelAction> action) {
        CompletionStage<CommandResult> cancel(OrderView order) {
            return action.orElseThrow().cancel(order);
        }
    }
}
