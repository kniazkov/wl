package com.kniazkov.war.ai.defense;

import com.kniazkov.war.ai.ferry.AssaultQuery.Moment;
import com.kniazkov.war.ai.projection.PresumedPosition;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.TurnView;

/** Связывает относительные сроки пути с раундом и порядком цветов. */
record DefenseClock(int firstRound, Side owner, Moment moment) {
    static DefenseClock from(TurnView turn, Side owner) {
        boolean orders = turn.phase().map(DefenseClock::orders).orElse(false);
        boolean passed = orders && turn.side().orElseThrow().compareTo(owner) > 0
                || turn.phase().orElse(null) == TurnPhase.PRODUCTION;
        // При скрытом служебном этапе не угадываем, что чужой ход уже завершён.
        // Рассматриваем самый ранний возможный срок, с видимыми очками только для своих.
        var movement = passed || turn.phase().map(DefenseClock::beforeMovement).orElse(false)
                ? Moment.FULL_TURN : Moment.CURRENT;
        return new DefenseClock(turn.round() + (passed ? 1 : 0), owner, movement);
    }

    static DefenseClock from(PresumedPosition position, Side owner) {
        int round = position.round() + (owner.compareTo(position.actor()) < 0 ? 1 : 0);
        return new DefenseClock(round, owner, owner == position.actor() ? Moment.CURRENT : Moment.FULL_TURN);
    }

    TurnMoment arrival(int relative) {
        return new TurnMoment(Math.addExact(firstRound, relative), owner);
    }

    int lastRound(TurnMoment attack) {
        return attack.round() - firstRound - (owner.compareTo(attack.side()) < 0 ? 0 : 1);
    }

    private static boolean beforeMovement(TurnPhase phase) {
        return phase == TurnPhase.PRODUCTION_NOTICE || phase == TurnPhase.PAYROLL
                || phase == TurnPhase.DESERTION_NOTICE || phase == TurnPhase.MOVEMENT;
    }

    private static boolean orders(TurnPhase phase) {
        return phase == TurnPhase.ORDERS || phase == TurnPhase.PICKUP || phase == TurnPhase.RUINS_REWARD
                || phase == TurnPhase.CASTLE_PRODUCTION || phase == TurnPhase.OBSERVATION_DECISION;
    }
}
