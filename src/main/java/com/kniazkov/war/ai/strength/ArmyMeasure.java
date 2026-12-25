package com.kniazkov.war.ai.strength;

import java.util.Map;
import java.util.OptionalDouble;

/**
 * Наступательная сила одной армии в заданном направлении.
 * @param total сумма исходных личных сил всех бойцов
 * @param offensive взвешенная наступательная сила A
 * @param meanTime средний срок по силам достижимых войск, пусто при отсутствии таких войск
 * @param unreachable сумма исходных сил бойцов без пути
 * @param contributions вклад каждого бойца ровно один раз
 */
public record ArmyMeasure(double total, double offensive, OptionalDouble meanTime, double unreachable,
                          Map<FighterRef, FighterContribution> contributions) {
    /** Фиксирует все индивидуальные вклады. */
    public ArmyMeasure {
        contributions = Map.copyOf(contributions);
    }

    /** {@return доля наступательной силы от исходной; ноль для пустой армии} */
    public double share() {
        return total == 0 ? 0 : offensive / total;
    }
}
