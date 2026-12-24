package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.CancelOrder;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;

/** Отмена заданий во время хода игрока после проверки ключа позиции сеансом. */
public enum OrderCancellation {
    /** Общий исполнитель для человека и ИИ. */
    INSTANCE;

    /**
     * Снимает задания только с выбранных воинов. Весь выбор проверяется до изменения очереди.
     * @param game текущая партия
     * @param side действующая сторона
     * @param command номера выбранных воинов
     * @return позиция и результат команды без записи на диск
     */
    public CommandExecution execute(GameState game, Side side, CancelOrder command) {
        return OrdersPhase.execute(game, side, () -> cancel(game, side, command));
    }

    private CommandExecution cancel(GameState game, Side side, CancelOrder command) {
        var updated = game.world().troops().tryCancel(side, command.units());
        if (updated.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
        }
        return CommandExecution.afterOrders(game, updated.orElseThrow());
    }
}
