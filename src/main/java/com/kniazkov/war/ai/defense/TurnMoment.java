package com.kniazkov.war.ai.defense;

import com.kniazkov.war.core.side.Side;
import java.util.Objects;

/**
 * Абсолютный момент в порядке игровых ходов.
 * @param round игровой раунд с единицы
 * @param side цвет, чей ход рассматривается
 */
public record TurnMoment(int round, Side side) implements Comparable<TurnMoment> {
    /** Проверяет номер раунда и цвет. */
    public TurnMoment {
        Objects.requireNonNull(side, "side");
        if (round < 1) {
            throw new IllegalArgumentException("Неверный раунд");
        }
    }

    @Override
    public int compareTo(TurnMoment other) {
        int comparison = Integer.compare(round, other.round);
        return comparison != 0 ? comparison : side.compareTo(other.side);
    }
}
