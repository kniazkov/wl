package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.event.CommandResult;
import com.kniazkov.war.core.event.MoveEvent;
import com.kniazkov.war.core.event.RejectionReason;
import com.kniazkov.war.engine.state.WorldState;
import java.util.List;
import java.util.Objects;

/**
 * Итог одного действия для сеанса. Игрок получает только результат команды.
 * Полное состояние нужно сеансу для продолжения партии и подготовки записи.
 */
public final class CommandExecution {
    private final GameState state;
    private final CommandResult result;
    private final List<MoveEvent> events;

    private CommandExecution(GameState state, CommandResult result) {
        this(state, result, List.of());
    }

    private CommandExecution(GameState state, CommandResult result, List<MoveEvent> events) {
        this.events = List.copyOf(events);
        this.state = Objects.requireNonNull(state, "state");
        this.result = result;
    }

    /** Учитывает и переходы, при которых меняется только место продолжения партии. */
    /** {@return последовательность действий для показа после успешного сохранения} */
    public List<MoveEvent> events() {
        return events;
    }

    CommandExecution withEvents(List<MoveEvent> moves) {
        return moves.isEmpty() ? this : new CommandExecution(state, result, moves);
    }

    static CommandExecution applied(GameState next) {
        return new CommandExecution(next, CommandResult.Applied.INSTANCE);
    }

    CommandExecution unchangedAt(GameState original) {
        return new CommandExecution(original, result);
    }

    static CommandExecution changed(GameState current, GameState next) {
        return current == next ? new CommandExecution(current, CommandResult.Unchanged.INSTANCE) : applied(next);
    }

    static CommandExecution afterOrders(GameState current, WorldState updated) {
        if (updated == current.world()) {
            return new CommandExecution(current, CommandResult.Unchanged.INSTANCE);
        }
        return applied(current.transition(updated, current.turn(), RoundMessages.EMPTY));
    }

    /**
     * Оставляет исходную позицию партии при отказе.
     * @param current позиция до проверки команды
     * @param reason причина отказа
     * @return исходная позиция и отказ для отправителя
     */
    public static CommandExecution rejected(GameState current, RejectionReason reason) {
        return new CommandExecution(current, new CommandResult.Rejected(reason));
    }

    /** {@return позиция после исполнения или прежний экземпляр, если команда ничего не изменила} */
    public GameState state() {
        return state;
    }

    /** {@return результат, доступный отправителю без доступа к состоянию ядра} */
    public CommandResult result() {
        return result;
    }
}
