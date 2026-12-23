package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.random.GameRandom;
import com.kniazkov.war.engine.state.WorldSnapshot;
import java.util.Objects;

/**
 * Одна точка возобновления раунда. География партии общая для всех её снимков.
 *
 * @param world позиция после всех завершённых действий
 * @param turn следующее действие в этой позиции
 * @param human цвет человека, в том числе после выбытия
 * @param messages ещё не закрытые сообщения игрока
 * @param random состояния игровых генераторов после завершённых действий
 */
public record GameSnapshot(WorldSnapshot world, TurnState turn, Side human, RoundMessages messages,
                           GameRandom random) {
    /**
     * Проверяет согласованность позиции, очереди и текущего этапа.
     * @throws IllegalArgumentException если продолжать раунд с этих данных нельзя
     */
    public GameSnapshot {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(turn, "turn");
        Objects.requireNonNull(human, "human");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(random, "random");
        new TurnOrder(world, human).validate(turn);
        messages.validate(turn, human);
    }
}
