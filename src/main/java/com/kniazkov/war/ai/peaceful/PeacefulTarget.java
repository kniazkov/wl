package com.kniazkov.war.ai.peaceful;

import com.kniazkov.war.core.map.Cell;
import java.util.Set;

/**
 * Структурная цель из одного исходного стека. Это ещё не подтверждённый маршрут.
 * @param cell каноническое место назначения
 * @param reasons все причины одного физического перехода
 * @param mandatory потенциальное спасение последнего замка
 * @param threat степень знания об угрозе месту назначения
 */
public record PeacefulTarget(Cell cell, Set<PeacefulReason> reasons, boolean mandatory, Threat threat) {
    /** Фиксирует причины без размножения одной цели. */
    public PeacefulTarget {
        reasons = Set.copyOf(reasons);
    }

    /** Угроза в течение ближайшего межходового интервала. */
    public enum Threat {
        /** Нет проверенной или явно непроверенной угрозы в переданных фактах. */
        NONE,
        /** Есть непроверенный маршрут, в том числе пропущенный из-за бюджета. */
        UNKNOWN,
        /** Общий P07 подтвердил возможность удара в модели. */
        POSSIBLE
    }
}
