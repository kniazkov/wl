package com.kniazkov.war.session.queue;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.command.request.CommandSink;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.subscription.PositionSource;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.GameSession;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.save.Autosave;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Один поток последовательно проверяет, исполняет и сохраняет команды всех сторон партии. */
public final class CommandQueue implements AutoCloseable {
    private final GameSession session;
    private final PositionPublisher positions;
    private final Autosave autosave;
    private final Consumer<SaveFailure> onFailure;
    private final ExecutorService worker;
    private final AtomicReference<SaveFailure> waiting = new AtomicReference<>();

    /**
     * Открывает собственный сеанс для новой или загруженной партии.
     * @param game начальная позиция
     * @param autosave запись в потоке сеанса
     * @param onFailure получатель сообщения о сбое, передаёт выбор игроку и возвращает управление
     */
    public CommandQueue(GameState game, Autosave autosave, Consumer<SaveFailure> onFailure) {
        session = new GameSession(game);
        positions = new PositionPublisher(session);
        this.autosave = Objects.requireNonNull(autosave, "autosave");
        this.onFailure = Objects.requireNonNull(onFailure, "onFailure");
        var factory = Thread.ofPlatform().name("wl-session-" + session.current().session()).factory();
        worker = Executors.newSingleThreadExecutor(factory);
    }

    /** {@return последняя подтверждённая позиция с готовыми представлениями игроков} */
    public SessionPosition current() {
        return session.current();
    }

    /**
     * Закрепляет за получателем сторону, от лица которой он будет видеть партию.
     * @param observer сторона по данным приложения
     * @return источник текущей позиции и последующих подтверждённых версий
     * @throws NullPointerException если сторона не задана
     */
    public PositionSource positions(Side observer) {
        return positions.forPlayer(observer);
    }

    /**
     * Подключает человека или ИИ к общей очереди с фиксированной стороной отправителя.
     * @param sender сторона по данным приложения
     * @return приёмник команд этой стороны
     */
    public CommandSink commands(Side sender) {
        Objects.requireNonNull(sender, "sender");
        return request -> submit(sender, request);
    }

    private CompletionStage<CommandResult> submit(Side sender, CommandRequest request) {
        Objects.requireNonNull(request, "request");
        try {
            return CompletableFuture.supplyAsync(() -> execute(sender, request), worker).minimalCompletionStage();
        } catch (RejectedExecutionException closed) {
            return CompletableFuture.failedStage(closed);
        }
    }

    private CommandResult execute(Side sender, CommandRequest request) {
        if (worker.isShutdown()) {
            throw new RejectedExecutionException("Сеанс закрыт");
        }
        try {
            return session.prepare(sender, request).orElseGet(this::save);
        } finally {
            if (session.pendingSave().isPresent()) {
                close();
            }
        }
    }

    private CommandResult save() {
        var snapshot = session.pendingSave().orElseThrow();
        while (true) {
            try {
                autosave.save(snapshot);
                return positions.confirm(snapshot);
            } catch (IOException cause) {
                if (!retry(cause)) {
                    throw new CompletionException(cause);
                }
            }
        }
    }

    private boolean retry(IOException cause) {
        var failure = new SaveFailure(cause);
        waiting.set(failure);
        try {
            if (worker.isShutdown()) {
                return false;
            }
            onFailure.accept(failure);
            return failure.awaitRetry() && !worker.isShutdown();
        } finally {
            waiting.compareAndSet(failure, null);
        }
    }

    /**
     * Закрывает подписки, прекращает приём команд и ожидание решения об ошибке.
     * Начатая запись может завершиться.
     * Запросы, до которых очередь не дошла, получат {@link RejectedExecutionException}.
     */
    @Override
    public void close() {
        worker.shutdown();
        positions.close();
        var failure = waiting.getAndSet(null);
        if (failure != null) {
            failure.exit();
        }
    }
}
