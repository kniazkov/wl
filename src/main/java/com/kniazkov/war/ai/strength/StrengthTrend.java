package com.kniazkov.war.ai.strength;

import java.util.Optional;

/**
 * Динамика одной пары, включая исходные составляющие для объяснения.
 * @param before оценки исходного раунда, если доступны
 * @param now оценки начала текущего раунда, если доступны
 */
public record StrengthTrend(Optional<Comparison> before, Optional<Comparison> now) {
    /** Направление сравнения без округления процентов. */
    public enum Direction {
        /** Недостаточно сопоставимых снимков или ещё не прошло ни одного раунда. */
        UNKNOWN,
        /** Соотношение не изменилось. */
        SAME,
        /** Наблюдатель догоняет соперника или увеличивает отрыв. */
        IMPROVING,
        /** Наблюдатель отстаёт или теряет преимущество. */
        WORSENING
    }

    /** {@return направление изменения отношения сил} */
    public Direction direction() {
        if (before.isEmpty() || now.isEmpty()) {
            return Direction.UNKNOWN;
        }
        var first = before.orElseThrow();
        var last = now.orElseThrow();
        if (first.round() == last.round() || !first.meaningful() || !last.meaningful()) {
            return Direction.UNKNOWN;
        }
        // Сравнение произведений не делит на нулевую силу и не округляет проценты.
        int sign = Double.compare(last.own().total() * first.opponent().total(),
                first.own().total() * last.opponent().total());
        return sign > 0 ? Direction.IMPROVING : sign < 0 ? Direction.WORSENING : Direction.SAME;
    }
}
