package com.kniazkov.war.session.queue;

import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.subscription.PositionSource;
import com.kniazkov.war.core.view.subscription.Subscription;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.session.GameSession;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/** Согласует подключение новых получателей с публикацией подтверждённой позиции. */
final class PositionPublisher implements AutoCloseable {
    private final GameSession session;
    private final Set<PositionDelivery> deliveries = new HashSet<>();
    private boolean closed;

    PositionPublisher(GameSession session) {
        this.session = session;
    }

    PositionSource forPlayer(Side observer) {
        Objects.requireNonNull(observer, "observer");
        return (executor, subscriber) -> subscribe(position -> position.forPlayer(observer), executor, subscriber);
    }

    PositionSource screen() {
        return (executor, subscriber) -> subscribe(SessionPosition::screen, executor, subscriber);
    }

    private synchronized Subscription subscribe(Function<SessionPosition, PlayerPosition> view,
                                                Executor executor,
                                                Consumer<? super PlayerPosition> subscriber) {
        if (closed) {
            throw new IllegalStateException("Сеанс закрыт");
        }
        var delivery = new PositionDelivery(view, executor, subscriber, this::remove);
        deliveries.add(delivery);
        delivery.offer(session.current());
        return delivery;
    }

    synchronized CommandResult confirm(GameSnapshot saved) {
        var result = session.confirm(saved);
        var current = session.current();
        deliveries.forEach(delivery -> delivery.offer(current));
        return result;
    }

    private synchronized void remove(PositionDelivery delivery) {
        deliveries.remove(delivery);
        delivery.discard();
    }

    @Override
    public synchronized void close() {
        closed = true;
        deliveries.forEach(PositionDelivery::discard);
        deliveries.clear();
    }
}
