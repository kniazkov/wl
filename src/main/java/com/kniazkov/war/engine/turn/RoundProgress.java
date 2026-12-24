package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.RejectionReason;

/** Переход ровно одного служебного этапа по инициативе владельца сеанса. */
public enum RoundProgress {
    /** Общий исполнитель переходов без ввода игрока. */
    INSTANCE;

    /**
     * Продолжает раунд после окончания показа или завершения расчёта.
     * @param game подтверждённая позиция
     * @return результат перехода или отказ там, где ждём решения игрока
     */
    public CommandExecution advance(GameState game) {
        var turn = game.turn();
        return switch (turn.phase()) {
            case PRODUCTION -> CommandExecution.applied(game.finishProduction());
            case PAYROLL -> CommandExecution.applied(game.settle(turn.side().orElseThrow()));
            case MOVEMENT -> CommandExecution.applied(game.refreshMovement());
            case ASSESSMENT -> CommandExecution.applied(game.finishAssessment(turn.side().orElseThrow()));
            case RECRUITMENT -> CommandExecution.applied(game.recruitment().check(turn.side().orElseThrow()));
            default -> CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        };
    }
}
