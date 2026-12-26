package com.kniazkov.war.core.view.strength;

import com.kniazkov.war.core.side.Side;
import java.util.Map;

/**
 * Оценки всех действующих сторон одним наблюдателем в начале раунда.
 * @param round номер раунда
 * @param sides оценки по цветам
 */
public record RoundStrength(int round, Map<Side, SideScore> sides) {
    /** Фиксирует оценки одного момента. */
    public RoundStrength {
        sides = Map.copyOf(sides);
        if (round < 1 || sides.isEmpty()) {
            throw new IllegalArgumentException("Недопустимый снимок оценки");
        }
    }

    /**
     * Возвращает силу действующей стороны, ноль для выбывшей (не включается в сравнение P13).
     * @param side цвет
     * @return составляющие силы
     */
    public SideScore score(Side side) {
        return sides.getOrDefault(side, SideScore.ZERO);
    }
}
