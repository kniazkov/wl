package com.kniazkov.war.session.command;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.turn.CommandExecution;
import com.kniazkov.war.engine.turn.GameDecision;
import com.kniazkov.war.session.position.SessionPosition;

/** Проверяет актуальность запроса в момент его обработки сеансом. */
public enum CommandProcessor {
    /** Общий обработчик без собственной копии ключа или позиции. */
    INSTANCE;

    /**
     * Проверяет ключ игрового окна независимо от цвета, который сейчас выполняет ход.
     * @param current позиция сеанса
     * @param request запрос с экрана
     * @return исполнение от имени человека либо ответ зрителю
     */
    public CommandExecution screen(SessionPosition current, CommandRequest request) {
        var human = current.game().snapshot().human();
        if (human.isPresent()) {
            return prepare(current, human.orElseThrow(), request);
        }
        if (!current.screen().key().equals(request.position())) {
            return CommandExecution.rejected(current.game(), RejectionReason.STALE_POSITION);
        }
        return GameDecision.INSTANCE.spectator(current.game(), request.command());
    }

    /**
     * Сверяет сеанс, версию и наблюдателя до обращения к диспетчеру.
     * @param current подтверждённая позиция сеанса
     * @param sender сторона отправителя по данным сеанса
     * @param request запрос с ключом, полученным при подготовке команды
     * @return подготовленный результат или отказ с исходной позицией при несовпадении ключей
     * @throws NullPointerException если отсутствует позиция, отправитель или запрос
     */
    public CommandExecution prepare(SessionPosition current, Side sender, CommandRequest request) {
        if (!current.key(sender).equals(request.position())) {
            return CommandExecution.rejected(current.game(), RejectionReason.STALE_POSITION);
        }
        return CommandExecutor.INSTANCE.execute(current.game(), sender, request.command());
    }
}
