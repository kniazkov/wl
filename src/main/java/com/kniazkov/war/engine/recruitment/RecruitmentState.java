package com.kniazkov.war.engine.recruitment;

import com.kniazkov.war.core.recruitment.KnightOffer;
import com.kniazkov.war.core.turn.TurnState;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.random.RandomGenerator;

/**
 * Закрытые сведения о найме одной стороны. Стартовый рыцарь в историю показов не входит.
 *
 * @param lastOfferRound последний фактический показ или пустое значение до первого показа
 * @param nextOfferRound назначенный срок, который может уже наступить
 * @param pendingOffer цена и свита, отложенные исключительно из-за нехватки мест
 */
public record RecruitmentState(OptionalInt lastOfferRound, int nextOfferRound, Optional<KnightOffer> pendingOffer) {
    private static final int FIRST = TurnState.FIRST_RECRUITMENT_ROUND;
    private static final int INTERVAL = 20;

    /**
     * Проверяет исходный срок или интервал от показа, включая обе границы.
     * @throws IllegalArgumentException если дата не могла быть назначена по правилам найма
     */
    public RecruitmentState {
        Objects.requireNonNull(lastOfferRound, "lastOfferRound");
        Objects.requireNonNull(pendingOffer, "pendingOffer");
        long earliest = lastOfferRound.isEmpty() ? FIRST : (long) lastOfferRound.getAsInt() + 1;
        long latest = (long) lastOfferRound.orElse(FIRST) + INTERVAL;
        if (lastOfferRound.orElse(FIRST) < FIRST || nextOfferRound < earliest || nextOfferRound > latest) {
            throw new IllegalArgumentException("Неверный срок найма " + nextOfferRound);
        }
    }

    /**
     * Назначает только срок первого предложения, без оценки будущей казны.
     * @param random генератор найма
     * @return начальное состояние со сроком от 5 до 25 включительно
     */
    public static RecruitmentState initial(RandomGenerator random) {
        return new RecruitmentState(OptionalInt.empty(), FIRST + random.nextInt(INTERVAL + 1), Optional.empty());
    }

    /**
     * Фиксирует первый показ нового предложения до ответа игрока.
     * @param round раунд фактического показа
     * @param random генератор найма
     * @return состояние с новым сроком через один или несколько раундов
     * @throws IllegalStateException если назначенный срок ещё не наступил
     */
    public RecruitmentState shown(int round, RandomGenerator random) {
        if (round < nextOfferRound) {
            throw new IllegalStateException("Срок предложения ещё не наступил");
        }
        int next = Math.addExact(round, 1 + random.nextInt(INTERVAL));
        return new RecruitmentState(OptionalInt.of(round), next, Optional.empty());
    }
}
