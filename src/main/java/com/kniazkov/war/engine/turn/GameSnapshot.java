package com.kniazkov.war.engine.turn;

import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.turn.TurnState;
import com.kniazkov.war.engine.random.GameRandom;
import com.kniazkov.war.engine.recruitment.RecruitmentState;
import com.kniazkov.war.engine.state.WorldSnapshot;
import java.util.Map;
import java.util.Objects;

/**
 * Одна точка возобновления раунда. География партии общая для всех её снимков.
 *
 * @param world позиция после всех завершённых действий
 * @param turn следующее действие в этой позиции
 * @param human цвет человека, в том числе после выбытия
 * @param messages оставшиеся сообщения и предложение, ожидающее решения
 * @param random состояния игровых генераторов после завершённых действий
 * @param recruitment сроки и отложенные предложения действующих сторон
 */
public record GameSnapshot(WorldSnapshot world, TurnState turn, Side human, RoundMessages messages,
                           GameRandom random, Map<Side, RecruitmentState> recruitment) {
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
        recruitment = Map.copyOf(recruitment);
        new TurnOrder(world, human).validate(turn);
        messages.validate(turn, human);
        if (!recruitment.keySet().equals(world.deployment().castleOwners())) {
            throw new IllegalArgumentException("Набор сроков найма не соответствует действующим сторонам");
        }
        for (RecruitmentState state : recruitment.values()) {
            if (state.lastOfferRound().orElse(0) > turn.round()
                    || state.pendingOffer().isPresent() && state.nextOfferRound() > turn.round()) {
                throw new IllegalArgumentException("Показ или отсрочка из будущего раунда");
            }
        }
        if (messages.recruitment().isPresent()) {
            var current = recruitment.get(turn.side().orElseThrow());
            if (current.lastOfferRound().orElse(0) != turn.round()) {
                throw new IllegalArgumentException("Предложение не отмечено в истории показов");
            }
        }
    }
}
