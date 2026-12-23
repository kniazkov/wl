package com.kniazkov.war.session.command;

import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.view.PositionKey;
import com.kniazkov.war.engine.command.CommandExecutor;
import com.kniazkov.war.engine.turn.CommandExecution;
import com.kniazkov.war.engine.turn.GameState;

/** Проверяет актуальность запроса в момент его обработки сеансом. */
public enum CommandProcessor {
    /** Общий обработчик без собственной копии ключа или позиции. */
    INSTANCE;

    /**
     * Сверяет сеанс, версию и наблюдателя до обращения к диспетчеру.
     * Владелец сеанса передаёт партию и актуальный ключ отправителя из одной подтверждённой позиции.
     * @param game текущая партия
     * @param current ключ отправителя по данным сеанса
     * @param request запрос с ключом, полученным при подготовке команды
     * @return подготовленный результат или отказ с исходной позицией при несовпадении ключей
     * @throws NullPointerException если отсутствует партия, текущий ключ или запрос
     */
    public CommandExecution prepare(GameState game, PositionKey current, CommandRequest request) {
        if (!current.equals(request.position())) {
            return CommandExecution.rejected(game, RejectionReason.STALE_POSITION);
        }
        return CommandExecutor.INSTANCE.execute(game, current.observer(), request.command());
    }
}
