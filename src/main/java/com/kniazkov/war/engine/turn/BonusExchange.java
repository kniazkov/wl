package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.BonusCommand.Answer;
import com.kniazkov.war.core.command.BonusCommand.Direction;
import com.kniazkov.war.core.command.BonusCommand.Transfer;
import com.kniazkov.war.core.command.BonusCommand;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnPhase;
import com.kniazkov.war.core.view.PickupView;

/** Управление вещами рыцарей на их собственной клетке. */
public enum BonusExchange {
    /** Общий исполнитель без состояния. */
    INSTANCE;

    /**
     * Проверяет допустимость действия в текущей позиции.
     * @param game партия после проверки ключа
     * @param side отправитель
     * @param command действие игрока
     * @return результат и позиция для сеанса
     */
    public CommandExecution execute(GameState game, Side side, BonusCommand command) {
        if (game.turn().phase() == TurnPhase.PICKUP) {
            return game.pickups().view(side).map(view -> answer(game, side, command, view))
                    .orElseGet(() -> CommandExecution.rejected(game, RejectionReason.WRONG_SIDE));
        }
        if (command instanceof Transfer transfer) {
            return OrdersPhase.execute(game, side, () -> transfer(game, side, transfer, false));
        }
        return CommandExecution.rejected(game, RejectionReason.WRONG_PHASE);
    }

    private CommandExecution answer(GameState game, Side side, BonusCommand command, PickupView view) {
        if (command == Answer.CLOSE) {
            return CommandExecution.applied(game.pickups().close(side, view.cell()));
        }
        if (view.knights().size() == 1 && command == Answer.TAKE_ALL) {
            return CommandExecution.applied(game.pickups().takeAll(side, view.cell()));
        }
        if (command instanceof Transfer move && view.knights().size() > 1
                && view.knights().stream().anyMatch(unit -> unit.id().equals(move.knight()))) {
            return transfer(game, side, move, true);
        }
        return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
    }

    private CommandExecution transfer(GameState game, Side side, Transfer move, boolean pending) {
        var world = game.world();
        var knight = world.unit(move.knight())
                .filter(unit -> unit.owner() == side && unit.type() == world.rules().units().knight());
        var location = world.troops().location(move.knight()).filter(world.bags()::accessible);
        if (knight.isEmpty() || location.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
        }
        var bag = world.bags().visibleTo(side, location.orElseThrow());
        int count = move.direction() == Direction.DROP ? knight.orElseThrow().bonuses().size()
                : bag.map(items -> items.bonuses().size()).orElse(0);
        if (move.indices().stream().anyMatch(index -> index >= count)) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
        }
        return apply(game, side, move, pending);
    }

    private CommandExecution apply(GameState game, Side side, Transfer move, boolean pending) {
        var world = game.world();
        if (pending) {
            return CommandExecution.applied(switch (move.direction()) {
                case DROP -> game.pickups().drop(side, move.knight(), move.indices());
                case PICK_UP -> game.pickups().pickUp(side, move.knight(), move.indices());
            });
        }
        return CommandExecution.afterOrders(game, switch (move.direction()) {
            case DROP -> world.bags().drop(side, move.knight(), move.indices());
            case PICK_UP -> world.bags().pickUp(side, move.knight(), move.indices());
        });
    }
}
