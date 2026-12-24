package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;

/** Исполняет команду «Конец хода» после проверки ключа позиции сеансом. */
public enum TurnCompletion {
    /** Общий исполнитель для человека и ИИ. */
    INSTANCE;

    /**
     * Передаёт ход следующей действующей стороне или переводит партию к общему выпуску войск.
     * Производство выполняется отдельным шагом.
     * @param game текущая партия
     * @param side сторона отправителя
     * @return новая позиция с местом продолжения или отказ с исходной позицией
     */
    public CommandExecution execute(GameState game, Side side) {
        return OrdersPhase.execute(game, side, () -> CommandExecution.applied(game.endTurn(side)));
    }
}
