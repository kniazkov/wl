package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import java.util.function.Supplier;

/** Допускает к исполнению команды этапа приказов только для активной стороны. */
final class OrdersPhase {
    private OrdersPhase() {
    }

    static CommandExecution execute(GameState game, Side side, Supplier<CommandExecution> action) {
        var turn = game.turn();
        if (turn.canIssueOrders(side)) {
            return action.get();
        }
        var reason = turn.phase() == TurnPhase.ORDERS ? RejectionReason.WRONG_SIDE : RejectionReason.WRONG_PHASE;
        return CommandExecution.rejected(game, reason);
    }
}
