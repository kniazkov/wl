package com.kniazkov.war.engine.command;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.turn.CommandExecution;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.engine.turn.OrderCancellation;
import com.kniazkov.war.engine.turn.TurnCompletion;
import java.util.Objects;

/** Выбирает исполнителя команды человека или ИИ по её типу. */
public enum CommandExecutor {
    /** Общий диспетчер без состояния партии. */
    INSTANCE;

    /**
     * Передаёт действие исполнителю после проверки ключа позиции сеансом.
     * Исполнитель проверяет право стороны выполнить действие на текущем этапе.
     * @param game текущая партия
     * @param side сторона, от лица которой сеанс принял команду
     * @param command действие и его параметры
     * @return результат для отправителя и позиция для сеанса
     * @throws NullPointerException если отсутствует партия, сторона или команда
     */
    public CommandExecution execute(GameState game, Side side, Command command) {
        Objects.requireNonNull(game, "game");
        Objects.requireNonNull(side, "side");
        return switch (command) {
            case CancelOrder cancel -> OrderCancellation.INSTANCE.execute(game, side, cancel);
            case EndTurn.INSTANCE -> TurnCompletion.INSTANCE.execute(game, side);
        };
    }
}
