package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.side.Side;
import java.util.Map;

/**
 * Полная оценка наступления одной стороны и независимые оценки направлений.
 * @param overall сила против хотя бы одного участника партии
 * @param against сила против конкретных цветов; эти величины нельзя складывать
 */
public record SideStrength(ArmyMeasure overall, Map<Side, ArmyMeasure> against) {
    /** Фиксирует оценки отдельных соперников. */
    public SideStrength {
        against = Map.copyOf(against);
    }
}
