package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.RecruitmentCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;

/** Ответ на предложение найма с условиями из текущего снимка. */
public enum RecruitmentDecision {
    /** Общий исполнитель без состояния. */
    INSTANCE;

    /**
     * Проверяет допустимость действия в текущей позиции.
     * @param game партия после проверки ключа
     * @param side отправитель
     * @param command действие игрока
     * @return результат и позиция для сеанса
     */
    public CommandExecution execute(GameState game, Side side, RecruitmentCommand command) {
        var expected = command == RecruitmentCommand.CLOSE_ARRIVALS
                ? TurnPhase.RECRUITMENT_ARRIVALS : TurnPhase.RECRUITMENT_DECISION;
        if (game.turn().phase() != expected) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        }
        if (game.turn().side().orElseThrow() != side) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_SIDE);
        }
        var recruitment = game.recruitment();
        return CommandExecution.applied(switch (command) {
            case ACCEPT -> recruitment.accept(side);
            case DECLINE -> recruitment.decline(side);
            case CLOSE_ARRIVALS -> recruitment.closeArrivals();
        });
    }
}
