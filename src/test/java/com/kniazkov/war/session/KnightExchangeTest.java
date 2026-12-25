package com.kniazkov.war.session;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.knights.KnightExchange;
import com.kniazkov.war.ai.turn.ComputerTurn;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.command.BonusCommand.Transfer;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.PickupView;
import com.kniazkov.war.engine.turn.GameState;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.kniazkov.war.core.bonus.Bonus.COMMAND_2;
import static com.kniazkov.war.core.bonus.Bonus.DEFENSE_4;
import static com.kniazkov.war.core.bonus.Bonus.INVULNERABILITY;
import static com.kniazkov.war.session.Orders.FIELD;
import static com.kniazkov.war.session.Orders.HOME;
import static com.kniazkov.war.session.Orders.TYPES;
import static com.kniazkov.war.session.Strait.view;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Настоящие команды компьютера с загрузкой позиции после каждой из них. */
final class KnightExchangeTest {
    @Test
    void protectsBothFrontsEvenWhenTheInitialValuesAreEqual() {
        var game = SessionScenario.orders(Side.BLUE);
        var left = game.world().troops().add(TYPES.knight(), Side.RED, FIELD);
        var right = left.state().troops().add(TYPES.knight(), Side.RED, FIELD);
        var world = right.state().withBonuses(left.id(), List.of(COMMAND_2, COMMAND_2))
                .withBonuses(right.id(), List.of(DEFENSE_4)).withRemainingMovement(left.id(), 0)
                .withRemainingMovement(right.id(), 0);
        var start = game.pickups().afterEvent(Side.RED, world, List.of());
        assertEquals(0.6, hold(start, left.id()) * hold(start, right.id()), 1e-10);
        var ai = computer(start);
        var drop = assertInstanceOf(Transfer.class, ai.next(view(start)));
        assertEquals(left.id(), drop.knight());
        assertEquals(Direction.DROP, drop.direction());
        var dropped = Orders.apply(start, drop);
        assertEquals(List.of(COMMAND_2), dropped.world().bags().at(FIELD).orElseThrow().bonuses());
        var take = new Transfer(right.id(), Direction.PICK_UP, Set.of(0));
        assertEquals(take, ai.next(view(dropped)));
        assertEquals(take, computer(dropped).next(view(dropped)));
        var end = Orders.apply(dropped, take);
        assertEquals(0.939136, hold(end, left.id()), 1e-10);
        assertEquals(0.939136, hold(end, right.id()), 1e-10);
        assertEquals(0, end.world().unit(left.id()).orElseThrow().remainingMovement());
        assertTrue(new KnightExchange().next(view(end).inspection()).isEmpty());
    }

    private double hold(GameState state, UnitId id) {
        var cavalry = TYPES.cavalry();
        var wave = BattleLine.visible(List.of(cavalry, cavalry), 0);
        var defenders = List.of(new Unit(new UnitId(100), cavalry, Side.RED), state.world().unit(id).orElseThrow());
        var defense = BattleLine.own(defenders, OptionalInt.empty());
        return 1 - BattleEstimate.calculate(List.of(wave), defense).victory().doubleValue();
    }

    @Test
    void gathersAllFiveShieldsAndClosesThePickupOnlyAfterTheLastTransfer() {
        var game = SessionScenario.orders(Side.BLUE);
        var first = game.world().troops().add(TYPES.knight(), Side.RED, HOME);
        var second = first.state().troops().add(TYPES.knight(), Side.RED, new Cell(4, 4));
        var third = second.state().troops().add(TYPES.knight(), Side.RED, new Cell(4, 3));
        var world = third.state().withBonuses(first.id(), java.util.Collections.nCopies(5, INVULNERABILITY))
                .bags().drop(Side.RED, first.id(), Set.of(2));
        var open = game.pickups().afterEvent(Side.RED, world, List.of(HOME));
        var pickup = assertInstanceOf(PickupView.class, view(open).pendingDecision().orElseThrow());
        assertEquals(List.of(INVULNERABILITY), pickup.bonuses());
        var ai = computer(open);
        var state = open;
        for (int i = 0; i < 3; i++) {
            var command = assertInstanceOf(Transfer.class, ai.next(view(state)));
            state = Orders.apply(state, command);
        }
        assertTrue(state.world().bags().at(HOME).isEmpty());
        var stack = view(state).inspection().ownStack(HOME).orElseThrow();
        assertEquals(List.of(1, 2, 2), stack.units().stream().map(unit -> unit.bonuses().size()).toList());
        assertEquals(BonusCommand.Answer.CLOSE, ai.next(view(state)));
        var resumed = Orders.apply(state, BonusCommand.Answer.CLOSE);
        assertTrue(view(resumed).canIssueOrders());
        assertTrue(new KnightExchange().next(view(resumed).inspection()).isEmpty());
    }

    @Test
    void swapsItemsByIdEvenWhenTheFirstDropChangesTheOrder() {
        var game = SessionScenario.orders(Side.BLUE);
        var guard = game.world().troops().add(TYPES.knight(), Side.RED, HOME);
        var scout = guard.state().troops().add(TYPES.knight(), Side.RED, HOME);
        var world = scout.state().withBonuses(guard.id(), List.of(COMMAND_2))
                .withBonuses(scout.id(), List.of(Bonus.DEFENSE_2)).troops()
                .assign(Side.RED, Set.of(scout.id()), List.of(new Cell(5, 3)));
        var current = game.pickups().afterEvent(Side.RED, world, List.of());
        var ai = computer(current);
        for (int i = 0; i < 4; i++) {
            var command = assertInstanceOf(Transfer.class, ai.next(view(current)));
            assertEquals(i < 2 ? Direction.DROP : Direction.PICK_UP, command.direction());
            current = Orders.apply(current, command);
        }
        assertEquals(List.of(Bonus.DEFENSE_2), current.world().unit(guard.id()).orElseThrow().bonuses());
        assertEquals(List.of(COMMAND_2), current.world().unit(scout.id()).orElseThrow().bonuses());
        assertEquals(world.troops().ordersAt(HOME), current.world().troops().ordersAt(HOME));
        assertTrue(new KnightExchange().next(view(current).inspection()).isEmpty());
    }

    @Test
    void oneKnightStillTakesEverythingInOneAction() {
        var game = SessionScenario.orders(Side.BLUE);
        var knight = game.world().troops().add(TYPES.knight(), Side.RED, FIELD);
        var world = knight.state().withBonuses(knight.id(), List.of(COMMAND_2, DEFENSE_4))
                .bags().drop(Side.RED, knight.id(), Set.of(0, 1));
        var start = game.pickups().afterEvent(Side.RED, world, List.of(FIELD));
        var answer = computer(start).next(view(start));
        assertEquals(BonusCommand.Answer.TAKE_ALL, answer);
        var end = Orders.apply(start, answer);
        assertEquals(List.of(COMMAND_2, DEFENSE_4), end.world().unit(knight.id()).orElseThrow().bonuses());
        assertTrue(view(end).canIssueOrders());
    }

    private ComputerTurn computer(GameState game) {
        return new ComputerTurn(new DistanceAtlas(game.world().map(), 4));
    }
}
