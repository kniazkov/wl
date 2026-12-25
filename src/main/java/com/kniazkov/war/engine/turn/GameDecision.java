package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.GameCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;

/** Ответ человека на сообщения партии, в том числе после выбытия. */
public enum GameDecision {
    /** Общий исполнитель без состояния. */
    INSTANCE;

    /**
     * Проверяет допустимость действия в текущей позиции.
     * @param game партия после проверки ключа
     * @param side отправитель
     * @param command действие игрока
     * @return результат и позиция для сеанса
     */
    public CommandExecution execute(GameState game, Side side, GameCommand command) {
        if (!game.snapshot().isHuman(side)) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_SIDE);
        }
        if (!available(game, command)) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        }
        return CommandExecution.applied(switch (command) {
            case CLOSE_PRODUCTION_NOTICE ->
                    game.closeProductionNotice(game.snapshot().messages().production().getFirst());
            case CLOSE_DESERTION_NOTICE -> game.closeDesertionNotice();
            case CLOSE_REWARD -> game.transition(game.world(),
                    TurnState.forSide(game.turn().round(), TurnPhase.ORDERS, side), RoundMessages.EMPTY);
            case OBSERVE -> game.elimination().observe();
            case FINISH -> game.elimination().finish();
        });
    }

    /**
     * Зритель партии ИИ вправе только завершить просмотр.
     * @param game подтверждённая позиция
     * @param command действие из игрового окна
     * @return завершение партии либо отказ
     */
    public CommandExecution spectator(GameState game, Command command) {
        if (game.snapshot().human().isPresent() || command != GameCommand.FINISH) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_SIDE);
        }
        if (!game.snapshot().observing()) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        }
        return CommandExecution.applied(game.elimination().finish());
    }

    private boolean available(GameState game, GameCommand command) {
        var phase = game.turn().phase();
        return switch (command) {
            case CLOSE_PRODUCTION_NOTICE -> phase == TurnPhase.PRODUCTION_NOTICE;
            case CLOSE_DESERTION_NOTICE -> phase == TurnPhase.DESERTION_NOTICE;
            case CLOSE_REWARD -> phase == TurnPhase.RUINS_REWARD;
            case OBSERVE -> phase == TurnPhase.OBSERVATION_DECISION;
            case FINISH -> phase == TurnPhase.VICTORY || phase == TurnPhase.OBSERVATION_DECISION
                    || game.snapshot().observing();
        };
    }
}
