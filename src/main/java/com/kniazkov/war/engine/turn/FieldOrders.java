package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.FieldCommand.Dismiss;
import com.kniazkov.war.core.command.FieldCommand.MoveTo;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.movement.Detachment;
import com.kniazkov.war.engine.movement.Itinerary;
import com.kniazkov.war.engine.movement.MoveQueue;
import com.kniazkov.war.engine.state.March;
import java.util.List;

/** Проверка выделения и запуск одного приказа или очереди. */
public enum FieldOrders {
    /** Общий исполнитель без состояния. */
    INSTANCE;

    /**
     * Проверяет допустимость действия в текущей позиции.
     * @param game партия после проверки ключа
     * @param side отправитель
     * @param command действие игрока
     * @return результат и позиция для сеанса
     */
    public CommandExecution execute(GameState game, Side side, FieldCommand command) {
        return OrdersPhase.execute(game, side, () -> switch (command) {
            case Dismiss dismiss -> dismiss(game, side, dismiss);
            case MoveTo move -> move(game, side, move);
            case FieldCommand.Continue next -> game.world().snapshot().orders().orderOf(next.member())
                    .filter(order -> order.issuer() == side)
                    .map(order -> follow(game, side, order))
                    .orElseGet(() -> CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION));
            case FieldCommand.Go.INSTANCE -> go(game, side);
        });
    }

    private CommandExecution dismiss(GameState game, Side side, Dismiss command) {
        var selected = Detachment.select(game.world(), side, command.units());
        if (selected.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
        }
        var group = selected.orElseThrow();
        if (!group.mayLeave(false)) {
            return CommandExecution.rejected(game, RejectionReason.UNSUPPORTED);
        }
        var world = game.world();
        for (var unit : group.units()) {
            world = world.removeUnit(unit.id());
        }
        return CommandExecution.applied(game.pickups().afterEvent(side, world, List.of(group.origin())));
    }

    private CommandExecution move(GameState game, Side side, MoveTo move) {
        var selected = Detachment.select(game.world(), side, move.units());
        if (selected.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_SELECTION);
        }
        if (!game.world().map().contains(move.target())) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_TARGET);
        }
        var group = selected.orElseThrow();
        var board = group.board();
        var target = board.site(move.target());
        var plan = new Itinerary(group);
        var goal = plan.goal(target);
        if (goal.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.INVALID_TARGET);
        }
        boolean near = board.adjacent(group.origin(), target);
        boolean shore = near && board.hostile(target, side) && !game.world().map().waterway(target);
        if (!group.mayLeave(shore)) {
            return CommandExecution.rejected(game, RejectionReason.UNSUPPORTED);
        }
        var path = plan.path(target, goal.orElseThrow(), List.of());
        if (path.isEmpty()) {
            return CommandExecution.rejected(game, RejectionReason.NO_ROUTE);
        }
        var assigned = new March(game.world()).assign(side, move.units(), path, goal.orElseThrow());
        var start = game.transition(assigned, game.turn(), RoundMessages.EMPTY);
        long number = assigned.snapshot().orders().lastSequence(side);
        var order = assigned.snapshot().orders().number(side, number).orElseThrow();
        var result = Movement.start(start, side, order, near);
        return CommandExecution.applied(result);
    }

    private CommandExecution follow(GameState game, Side side, MoveOrder order) {
        var next = Movement.run(game, side, List.of(order.sequence()), order.goal().awaiting());
        return CommandExecution.changed(game, next);
    }

    private CommandExecution go(GameState game, Side side) {
        var focus = game.world().snapshot().orders().awaiting(side);
        if (focus.isPresent()) {
            return follow(game, side, focus.orElseThrow());
        }
        var queue = new MoveQueue(game.world(), side);
        return CommandExecution.changed(game, Movement.run(game, side, queue.sequences(), false));
    }
}
