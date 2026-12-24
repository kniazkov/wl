package com.kniazkov.war.core.turn;

import com.kniazkov.war.core.side.Side;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Наличие стороны у этапа само по себе не даёт ей права отдавать приказы. */
final class TurnStateTest {
    @Test
    void onlyTheActingSideCanIssueOrders() {
        for (var active : Side.values()) {
            var turn = TurnState.forSide(1, TurnPhase.ORDERS, active);
            for (var player : Side.values()) {
                assertEquals(player == active, turn.canIssueOrders(player));
            }
        }
    }

    @Test
    void otherPhasesDoNotAcceptOrdersEvenFromTheNamedSide() {
        for (var phase : TurnPhase.values()) {
            if (phase != TurnPhase.ORDERS) {
                var turn = phase.bySide() ? TurnState.forSide(5, phase, Side.RED) : TurnState.global(5, phase);
                for (var player : Side.values()) {
                    assertFalse(turn.canIssueOrders(player), phase.name());
                }
            }
        }
    }
}
