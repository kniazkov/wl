package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.command.EndTurn;
import com.kniazkov.war.core.command.FieldCommand;
import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.engine.state.March;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.function.Function;

/** Связывает повторное нажатие с последней остановкой на этом ходу. */
public enum OrderFocus {
    /** Проверка без хранения выделения между вызовами. */
    INSTANCE;

    /**
     * При смене действия снимает готовность к бою. Отклонённый или пустой приказ оставляет прежнюю позицию.
     * @param game текущая партия
     * @param side отправитель
     * @param command новая команда
     * @param action её исполнитель
     * @return результат после проверки фокуса
     */
    public CommandExecution execute(GameState game, Side side, Command command,
                                    Function<GameState, CommandExecution> action) {
        if (!game.turn().canIssueOrders(side) || command == FieldCommand.Go.INSTANCE) {
            return action.apply(game);
        }
        var world = clear(game, side, command);
        if (world == game.world()) {
            return action.apply(game);
        }
        var result = action.apply(game.transition(world, game.turn(), RoundMessages.EMPTY));
        return result.result().changed() ? result : result.unchangedAt(game);
    }

    private WorldState clear(GameState game, Side side, Command command) {
        var world = game.world();
        var focus = world.snapshot().orders().awaiting(side);
        if (focus.isEmpty() || continues(command, focus.orElseThrow())) {
            return world;
        }
        var order = focus.orElseThrow();
        if (command == EndTurn.INSTANCE && order.goal().pursued().isPresent()) {
            return world.troops().cancel(side, order.members());
        }
        return new March(world).redirect(order, List.of(order.destination()), order.goal().waiting(false));
    }

    private boolean continues(Command command, MoveOrder order) {
        return command instanceof FieldCommand.Continue next && order.members().contains(next.member());
    }
}
