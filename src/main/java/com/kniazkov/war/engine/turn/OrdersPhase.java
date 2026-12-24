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
        if (game.turn().phase() != TurnPhase.ORDERS) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
        }
        if (game.turn().side().orElseThrow() != side) {
            return CommandExecution.rejected(game, RejectionReason.WRONG_SIDE);
        }
        return action.get();
    }
}
