package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.state.WorldState;
import java.util.Optional;

/**
 * Следующее действие с учётом незакрытых окон. Итог партии и выбор наблюдения имеют приоритет.
 * @param turn место продолжения
 * @param pickups очереди подбора после проверки доступности
 * @param castle замок, управление которым ожидается или уже открыто
 */
record TurnContinuation(TurnState turn, PendingPickups pickups, Optional<Cell> castle) {
    static TurnContinuation prepare(GameSnapshot previous, WorldState world, TurnState next, PendingPickups pending) {
        if (next.phase() != TurnPhase.ORDERS) {
            var castle = next.phase().allowsPendingCastle() ? previous.pendingCastle() : Optional.<Cell>empty();
            return new TurnContinuation(next, pending, castle);
        }
        Side side = next.side().orElseThrow();
        Optional<Cell> castle = Optional.empty();
        if (previous.turn().phase() == TurnPhase.PICKUP) {
            castle = previous.pendingCastle();
        } else if (previous.turn().phase() == TurnPhase.ORDERS) {
            castle = captured(previous, world, side);
            if (castle.isPresent()) {
                pending = pending.afterEvent(world, castle.orElseThrow());
            }
        }
        pending = pending.beforeOrders(world, side);
        if (!pending.queue(side).isEmpty()) {
            next = TurnState.forSide(next.round(), TurnPhase.PICKUP, side);
        } else if (castle.isPresent()) {
            next = TurnState.forSide(next.round(), TurnPhase.CASTLE_PRODUCTION, side);
        }
        return new TurnContinuation(next, pending, castle);
    }

    private static Optional<Cell> captured(GameSnapshot previous, WorldState world, Side side) {
        if (side != previous.human() || previous.turn().side().orElseThrow() != side) {
            return Optional.empty();
        }
        var before = previous.world().deployment().castlesInCaptureOrder(side);
        var after = world.snapshot().deployment().castlesInCaptureOrder(side);
        if (after.size() == before.size()) {
            return Optional.empty();
        }
        if (after.size() != before.size() + 1) {
            throw new IllegalArgumentException("За одно действие можно захватить один замок");
        }
        Cell castle = after.getLast();
        if (world.castles().at(castle).order().isPresent()) {
            throw new IllegalArgumentException("При захвате замка прежний заказ отменяется");
        }
        return Optional.of(castle);
    }
}
