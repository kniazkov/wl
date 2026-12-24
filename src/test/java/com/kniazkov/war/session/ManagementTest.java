package com.kniazkov.war.session;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.command.BonusCommand.Transfer;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.command.request.CommandRequest;
import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.engine.turn.GameSnapshot;
import com.kniazkov.war.session.queue.CommandQueue;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Управление замком, подтверждение потери прогресса и перенос отдельных экземпляров вещей. */
final class ManagementTest {
    @Test
    void productionAndUpgradesUseCurrentOwnershipAndBalance() {
        var game = Orders.start(Orders.world());
        var castle = new Cell(4, 4);
        var pay = new CastleCommand.Upgrade(castle);
        var cost = game.world().castles().at(castle).upgradeCost(1).orElseThrow();
        var upgraded = Orders.apply(game, pay);
        long expected = game.world().economy().of(Side.RED).gold() - cost;
        assertEquals(expected, upgraded.world().economy().of(Side.RED).gold());
        Orders.reject(upgraded, Side.RED, pay, RejectionReason.UNAVAILABLE);
        Orders.reject(game, Side.RED, new CastleCommand.Upgrade(Orders.ENEMY), RejectionReason.INVALID_TARGET);
        Orders.reject(game, Side.RED, new CastleCommand.Upgrade(new Cell(64, 0)), RejectionReason.INVALID_TARGET);
        var order = new CastleCommand.Production(castle, Optional.of(Orders.TYPES.catapult()), false);
        var started = Orders.apply(upgraded, order);
        Orders.unchanged(started, order);
        var blue = Orders.apply(started, EndTurn.INSTANCE);
        var next = Orders.advance(Orders.apply(blue, Side.BLUE, EndTurn.INSTANCE));
        var stop = new CastleCommand.Production(castle, Optional.empty(), false);
        Orders.reject(next, Side.RED, stop, RejectionReason.CONFIRMATION_REQUIRED);
        var stopped = Orders.apply(next, new CastleCommand.Production(castle, Optional.empty(), true));
        assertTrue(stopped.world().castles().at(castle).order().isEmpty());
        Orders.unchanged(stopped, stop);
    }

    @Test
    void transferUsesIndicesOfSpecificCopiesAndRejectsAnInvalidSetAtomically() {
        var first = Orders.world().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var second = first.state().troops().add(Orders.TYPES.knight(), Side.RED, Orders.FIELD);
        var items = List.of(Bonus.COMMAND_1, Bonus.COMMAND_2, Bonus.COMMAND_1);
        var game = Orders.start(second.state().withBonuses(first.id(), items));
        var move = new Transfer(first.id(), Direction.DROP, Set.of(0, 3));
        Orders.reject(game, Side.RED, move, RejectionReason.INVALID_SELECTION);
        var bag = Orders.apply(game, new Transfer(first.id(), Direction.DROP, Set.of(2)));
        var taken = Orders.apply(bag, new Transfer(second.id(), Direction.PICK_UP, Set.of(0)));
        assertEquals(items.subList(0, 2), taken.world().unit(first.id()).orElseThrow().bonuses());
        assertEquals(List.of(Bonus.COMMAND_1), taken.world().unit(second.id()).orElseThrow().bonuses());
        assertTrue(taken.world().bags().at(Orders.FIELD).isEmpty());
        var dismissed = Orders.apply(taken, new Dismiss(Set.of(first.id())));
        assertEquals(TurnPhase.PICKUP, dismissed.turn().phase());
        var collected = Orders.apply(dismissed, BonusCommand.Answer.TAKE_ALL);
        assertEquals(3, collected.world().unit(second.id()).orElseThrow().bonuses().size());
    }

    @Test
    void inputCollectionsAreFrozenAndBounded() {
        var ids = new HashSet<>(Set.of(new UnitId(1)));
        var move = new MoveTo(ids, Orders.FIELD);
        var dismiss = new Dismiss(ids);
        ids.clear();
        assertEquals(Set.of(new UnitId(1)), move.units());
        assertEquals(move.units(), dismiss.units());
        assertThrows(IllegalArgumentException.class, () -> new Dismiss(ids));
        assertThrows(IllegalArgumentException.class, () -> new Transfer(new UnitId(1), Direction.DROP, Set.of(-1)));
        assertThrows(IllegalArgumentException.class, () -> new Transfer(new UnitId(1), Direction.PICK_UP, Set.of()));
    }

    @Test
    void serviceStagesShareTheSaveQueueAndCannotSkipInput() {
        var saves = new ArrayList<GameSnapshot>();
        try (var queue = new CommandQueue(SessionScenario.orders(Side.RED), saves::add, failure -> failure.exit())) {
            var orders = queue.current();
            var denied = new CommandResult.Rejected(RejectionReason.WRONG_PHASE);
            assertEquals(denied, queue.advance(orders).toCompletableFuture().join());
            for (var side : List.of(Side.RED, Side.BLUE)) {
                var request = new CommandRequest(queue.current().key(side), EndTurn.INSTANCE);
                var result = queue.commands(side).submit(request).toCompletableFuture().join();
                assertEquals(CommandResult.Applied.INSTANCE, result);
            }
            var production = queue.current();
            assertEquals(TurnPhase.PRODUCTION, production.game().turn().phase());
            assertEquals(CommandResult.Applied.INSTANCE, queue.advance(production).toCompletableFuture().join());
            var stale = new CommandResult.Rejected(RejectionReason.STALE_POSITION);
            assertEquals(stale, queue.advance(production).toCompletableFuture().join());
            for (int i = 0; i < 4; i++) {
                var result = queue.advance(queue.current()).toCompletableFuture().join();
                assertEquals(CommandResult.Applied.INSTANCE, result);
            }
            assertEquals(7, saves.size());
            assertTrue(queue.current().forPlayer(Side.RED).canIssueOrders());
            assertEquals(2, queue.current().forPlayer(Side.RED).round());
        }
    }
}
