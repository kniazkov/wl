package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.side.Side;
import java.util.Map;

/**
 * Независимый результат P08 по всем известным сторонам.
 * @param sides оценки всех участников, в том числе пустых армий
 * @param halfLife период полуспада, использованный в расчёте
 */
public record ArmyStrengthReport(Map<Side, SideStrength> sides, double halfLife) {
    /** Фиксирует оценки. */
    public ArmyStrengthReport {
        sides = Map.copyOf(sides);
    }
}
