package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.view.strength.RoundStrength;
import java.util.Optional;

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
        return advance(game, Optional.empty());
    }

    /**
     * Продолжает раунд с оценкой текущего наблюдателя, если она предоставлена.
     * @param game подтверждённая позиция
     * @param strength результат этапа оценки
     * @return результат перехода
     */
    public CommandExecution advance(GameState game, Optional<RoundStrength> strength) {
        var turn = game.turn();
        return switch (turn.phase()) {
            case PRODUCTION -> CommandExecution.applied(game.finishProduction());
            case PAYROLL -> CommandExecution.applied(game.settle(turn.side().orElseThrow()));
            case MOVEMENT -> CommandExecution.applied(game.refreshMovement());
            case ASSESSMENT -> CommandExecution.applied(assessed(game, strength));
            case RECRUITMENT -> CommandExecution.applied(game.recruitment().check(turn.side().orElseThrow()));
            default -> CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        };
    }
    private static GameState assessed(GameState game, Optional<RoundStrength> strength) {
        var side = game.turn().side().orElseThrow();
        var snapshot = game.snapshot();
        var history = strength.map(value -> snapshot.strengths().record(side, game.turn().round(),
                snapshot.world().deployment().castleOwners(), value)).orElse(snapshot.strengths());
        var updated = game.finishAssessment(side);
        return new GameState(updated.world(), updated.snapshot().withStrengths(history));
    }
}
