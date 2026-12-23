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
 * @param pendingPickups места подбора в порядке ожидания для каждой стороны
 */
public record GameSnapshot(WorldSnapshot world, TurnState turn, Side human, RoundMessages messages,
                           GameRandom random, Map<Side, RecruitmentState> recruitment, PendingPickups pendingPickups) {
    /**
     * Создаёт позицию без ожидающих предложений подбора.
     * @param world позиция после всех завершённых действий
     * @param turn следующее действие
     * @param human цвет человека
     * @param messages оставшиеся сообщения
     * @param random состояния генераторов
     * @param recruitment данные найма
     */
    public GameSnapshot(WorldSnapshot world, TurnState turn, Side human, RoundMessages messages,
                        GameRandom random, Map<Side, RecruitmentState> recruitment) {
        this(world, turn, human, messages, random, recruitment, PendingPickups.EMPTY);
    }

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
        Objects.requireNonNull(pendingPickups, "pendingPickups");
        recruitment = Map.copyOf(recruitment);
        new TurnOrder(world, human).validate(turn);
        messages.validate(turn, human);
        pendingPickups.validate(turn, world.deployment().castleOwners());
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
