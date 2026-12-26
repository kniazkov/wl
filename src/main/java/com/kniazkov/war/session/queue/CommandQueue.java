package com.kniazkov.war.session.queue;

import com.kniazkov.war.core.command.request.CommandSink;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.view.AssessmentProgress;
import com.kniazkov.war.core.view.StrengthAssessment;
import com.kniazkov.war.core.view.subscription.PositionSource;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.GameSession;
import com.kniazkov.war.session.position.SessionPosition;
import com.kniazkov.war.session.save.Autosave;
import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Один поток последовательно проверяет, исполняет и сохраняет команды всех сторон партии. */
public final class CommandQueue implements AutoCloseable {
    private final GameSession session;
    private final PositionPublisher positions;
    private final Autosave autosave;
    private final Consumer<SaveFailure> onFailure;
    private final ExecutorService worker;
    private final Preparation preparation = new Preparation();
    private final AtomicReference<SaveFailure> waiting = new AtomicReference<>();

    /**
     * Открывает собственный сеанс для новой или загруженной партии.
     * @param game начальная позиция
     * @param autosave запись в потоке сеанса
     * @param onFailure получатель сообщения о сбое, передаёт выбор игроку и возвращает управление
     */
    public CommandQueue(GameState game, Autosave autosave, Consumer<SaveFailure> onFailure) {
        this(game, autosave, onFailure, StrengthAssessment.NONE);
    }

    /**
     * Открывает очередь с оценщиком начала раунда.
     * @param game начальная позиция
     * @param autosave запись перехода
     * @param onFailure обработчик ошибки записи
     * @param assessment внешний расчёт оценок наблюдателя
     */
    public CommandQueue(GameState game, Autosave autosave, Consumer<SaveFailure> onFailure,
                        StrengthAssessment assessment) {
        session = new GameSession(game, assessment);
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
        return request -> {
            Objects.requireNonNull(request, "request");
            return submit(() -> session.prepare(sender, request));
        };
    }

    /**
     * Выполняет одну служебную операцию в той же очереди, что и команды.
     * Вызывается владельцем сеанса после завершения показа или оценки.
     * @param expected ожидаемая позиция
     * @return итог после подтверждения записи
     */
    public CompletionStage<CommandResult> advance(SessionPosition expected) {
        return advance(expected, AssessmentProgress.IGNORE);
    }

    /**
     * Подключает получателя открытого прогресса только на время одного служебного перехода.
     * @param expected ожидаемая позиция
     * @param progress синхронный получатель счётчиков, не блокирующий поток сеанса
     * @return итог перехода после записи
     */
    public CompletionStage<CommandResult> advance(SessionPosition expected, Consumer<AssessmentProgress> progress) {
        return advance(expected, progress, () -> { });
    }

    /**
     * Дополнительно сообщает о начале непрерываемой записи уже подготовленного перехода.
     * @param expected ожидаемая позиция
     * @param progress получатель счётчиков оценки
     * @param saving неблокирующее уведомление после границы отмены вычисления
     * @return итог после подтверждения записи
     */
    public CompletionStage<CommandResult> advance(SessionPosition expected, Consumer<AssessmentProgress> progress,
                                                   Runnable saving) {
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(progress, "progress");
        Objects.requireNonNull(saving, "saving");
        return submit(() -> session.advance(expected, progress), saving);
    }

    /** {@return подтверждённые позиции для человека, играющего или наблюдающего с начала} */
    public PositionSource screenPositions() {
        return positions.screen();
    }

    /** {@return приём запросов игрового окна с проверкой прав человека или зрителя} */
    public CommandSink screenCommands() {
        return request -> submit(() -> session.prepareScreen(request));
    }

    private CompletionStage<CommandResult> submit(Supplier<Optional<CommandResult>> operation) {
        return submit(operation, () -> { });
    }

    private CompletionStage<CommandResult> submit(Supplier<Optional<CommandResult>> operation, Runnable saving) {
        try {
            return CompletableFuture.supplyAsync(() -> execute(operation, saving), worker).minimalCompletionStage();
        } catch (RejectedExecutionException closed) {
            return CompletableFuture.failedStage(closed);
        }
    }

    private CommandResult execute(Supplier<Optional<CommandResult>> operation, Runnable saving) {
        if (worker.isShutdown()) {
            throw new RejectedExecutionException("Сеанс закрыт");
        }
        try {
            return preparation.run(operation).orElseGet(() -> save(saving));
        } finally {
            if (session.pendingSave().isPresent()) {
                close();
            }
        }
    }

    private CommandResult save(Runnable saving) {
        preparation.commit();
        notifySaving(saving);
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

    private static void notifySaving(Runnable saving) {
        try {
            saving.run();
        } catch (RuntimeException failure) {
            // Ошибка отображения не отменяет уже начатую запись.
            System.err.println(failure.getMessage());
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
     * Прекращает подготовку следующего перехода при отмене открытия партии.
     * Если запись снимка уже начата, она заканчивается без прерывания.
     * Метод не ждёт окончания рабочего потока.
     */
    public void cancelPreparation() {
        preparation.cancel();
        close();
    }

    /**
     * Закрывает очередь и дожидается окончания рабочего потока, не прерывая запись.
     * Вызывается владельцем профиля вне очереди окна и самого рабочего потока.
     */
    public void awaitClosed() {
        close();
        boolean interrupted = false;
        try {
            while (!worker.isTerminated()) {
                try {
                    worker.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
                } catch (InterruptedException cancelled) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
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
