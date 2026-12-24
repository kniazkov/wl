package com.kniazkov.war.session;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.session.command.CommandProcessor;
import com.kniazkov.war.session.position.SessionPosition;
import java.util.Objects;
import java.util.Optional;

/**
 * Владелец подтверждённой позиции партии и одного перехода, ожидающего записи.
 * Подготовка и подтверждение последовательны. Во время записи читатели видят прежнюю позицию.
 */
public final class GameSession {
    private volatile SessionPosition current;
    private SessionPosition pending;

    /**
     * Открывает сеанс для новой или загруженной партии.
     * @param game начальная позиция
     */
    public GameSession(GameState game) {
        current = new SessionPosition(game);
    }

    /** {@return последняя подтверждённая позиция вместе с представлениями всех сторон} */
    public SessionPosition current() {
        return current;
    }

    /**
     * Обрабатывает очередную команду. Если нужна запись, результат будет доступен при подтверждении.
     * @param sender сторона отправителя по данным сеанса
     * @param request запрос игрока
     * @return отказ или результат без изменений, пустой результат до подтверждения записи
     * @throws IllegalStateException если предыдущий переход ещё не записан
     * @see #pendingSave()
     * @see #confirm(GameSnapshot)
     */
    public synchronized Optional<CommandResult> prepare(Side sender, CommandRequest request) {
        if (pending != null) {
            throw new IllegalStateException("Предыдущий переход ожидает записи");
        }
        var execution = CommandProcessor.INSTANCE.prepare(current, sender, request);
        if (!execution.result().changed()) {
            return Optional.of(execution.result());
        }
        pending = current.next(execution.state());
        return Optional.empty();
    }

    /**
     * При повторной попытке записи возвращает тот же снимок без повторного исполнения команды.
     * @return снимок для записи или пустой результат при отсутствии перехода
     */
    public synchronized Optional<GameSnapshot> pendingSave() {
        return pending == null ? Optional.empty() : Optional.of(pending.game().snapshot());
    }

    /**
     * Публикует подготовленную позицию после успешного автосохранения.
     * @param saved исходный экземпляр снимка, запись которого подтверждена
     * @return результат исполненной команды для отправителя
     * @throws IllegalStateException если запись не ожидается или подтверждён другой снимок
     */
    public synchronized CommandResult confirm(GameSnapshot saved) {
        Objects.requireNonNull(saved, "saved");
        if (pending == null || pending.game().snapshot() != saved) {
            throw new IllegalStateException("Подтверждение не относится к ожидающей записи");
        }
        current = pending;
        pending = null;
        return CommandResult.Applied.INSTANCE;
    }
}
