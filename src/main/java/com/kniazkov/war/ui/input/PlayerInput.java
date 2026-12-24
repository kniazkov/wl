package com.kniazkov.war.ui.input;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.command.request.CommandSink;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.view.PlayerPosition;
import com.kniazkov.war.core.view.subscription.PositionSource;
import com.kniazkov.war.core.view.subscription.Subscription;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Общий приёмник игровых действий человека на одном экране партии.
 * Все обращения и обновления экрана выполняются в потоке интерфейса.
 */
public final class PlayerInput implements CommandSink, AutoCloseable {
    private final CommandSink commands;
    private final Executor uiExecutor;
    private final CommandControls controls;
    private Subscription subscription;
    private PendingCommand pending;
    private boolean closed;

    /**
     * Создаёт общий приёмник для кнопок, горячих клавиш и команд на карте.
     * @param commands приёмник сеанса для стороны человека
     * @param uiExecutor диспетчер потока интерфейса
     * @param controls управление доступностью действий и показом отказов
     */
    public PlayerInput(CommandSink commands, Executor uiExecutor, CommandControls controls) {
        this.commands = Objects.requireNonNull(commands, "commands");
        this.uiExecutor = Objects.requireNonNull(uiExecutor, "uiExecutor");
        this.controls = Objects.requireNonNull(controls, "controls");
    }

    /**
     * Подключает экран к позициям человека. Новая версия считается показанной только после
     * обновления всех элементов, по которым игрок может отдать приказ.
     * @param positions источник позиций той же стороны, что и приёмник команд
     * @param display обновление экрана в потоке интерфейса
     * @throws IllegalStateException если экран уже подключён или закрыт
     */
    public void connect(PositionSource positions, Consumer<PlayerPosition> display) {
        if (closed || subscription != null) {
            throw new IllegalStateException("Экран уже подключён или закрыт");
        }
        Objects.requireNonNull(display, "display");
        subscription = positions.subscribe(uiExecutor, position -> {
            if (!closed) {
                display.accept(position);
                if (pending != null && pending.markDisplayed(position.key())) {
                    release();
                }
            }
        });
    }

    /**
     * Отправляет одно действие и сразу блокирует следующие. Нажатия во время блокировки,
     * до подключения или после отключения экрана завершаются локально с {@link CancellationException}.
     * @param request запрос с ключом показанной позиции
     * @return ответ сеанса после обработки в интерфейсе или отмена пропущенного нажатия
     */
    @Override
    public CompletionStage<CommandResult> submit(CommandRequest request) {
        Objects.requireNonNull(request, "request");
        if (closed || subscription == null || pending != null) {
            return CompletableFuture.failedStage(new CancellationException("Игровые действия недоступны"));
        }
        pending = new PendingCommand(request.position());
        try {
            controls.commandsBlocked(true);
            return commands.submit(request).whenCompleteAsync(this::completed, uiExecutor)
                    .toCompletableFuture().minimalCompletionStage();
        } catch (RuntimeException failure) {
            release();
            throw failure;
        }
    }

    private void completed(CommandResult result, Throwable failure) {
        if (closed) {
            return;
        }
        if (failure != null) {
            release();
            return;
        }
        switch (result) {
            case CommandResult.Applied ignored -> {
                if (pending.markApplied()) {
                    release();
                }
            }
            case CommandResult.Unchanged ignored -> release();
            case CommandResult.Rejected(var reason) -> {
                try {
                    controls.showRejection(reason);
                } finally {
                    release();
                }
            }
        }
    }

    private void release() {
        pending = null;
        if (!closed) {
            controls.commandsBlocked(false);
        }
    }

    /** Отключает экран. Поздний ответ команды больше не меняет его элементы. */
    @Override
    public void close() {
        if (!closed) {
            closed = true;
            pending = null;
            if (subscription != null) {
                subscription.close();
            }
        }
    }
}
