package com.kniazkov.war.session.queue;

import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.subscription.Subscription;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/** Очередь одной подписки. Первая позиция остаётся в очереди до завершения вызова получателя. */
final class PositionDelivery implements Subscription {
    private static final System.Logger LOG = System.getLogger(PositionDelivery.class.getName());
    private final Function<SessionPosition, PlayerPosition> view;
    private final Executor executor;
    private final Consumer<? super PlayerPosition> subscriber;
    private final Consumer<PositionDelivery> remove;
    private final ArrayDeque<PlayerPosition> pending = new ArrayDeque<>();

    PositionDelivery(Function<SessionPosition, PlayerPosition> view, Executor executor,
                     Consumer<? super PlayerPosition> subscriber, Consumer<PositionDelivery> remove) {
        this.view = view;
        this.executor = Objects.requireNonNull(executor, "executor");
        this.subscriber = Objects.requireNonNull(subscriber, "subscriber");
        this.remove = remove;
    }

    synchronized void offer(SessionPosition position) {
        pending.addLast(view.apply(position));
        if (pending.size() == 1) {
            // Даже исполнитель Runnable::run не должен вызвать получателя в потоке сеанса.
            Thread.startVirtualThread(this::dispatch);
        }
    }

    private void dispatch() {
        try {
            executor.execute(this::deliver);
        } catch (RuntimeException failure) {
            failed(failure);
        }
    }

    private void deliver() {
        PlayerPosition position;
        synchronized (this) {
            position = pending.peekFirst();
        }
        if (position == null) {
            return;
        }
        try {
            subscriber.accept(position);
        } catch (RuntimeException failure) {
            failed(failure);
            return;
        }
        synchronized (this) {
            pending.pollFirst();
            if (!pending.isEmpty()) {
                Thread.startVirtualThread(this::dispatch);
            }
        }
    }

    private void failed(RuntimeException failure) {
        close();
        LOG.log(System.Logger.Level.ERROR, "Остановлена доставка позиций подписчику", failure);
    }

    @Override
    public void close() {
        remove.accept(this);
    }

    synchronized void discard() {
        pending.clear();
    }
}
