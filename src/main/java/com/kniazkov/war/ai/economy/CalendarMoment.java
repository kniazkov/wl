package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.side.Side;
import java.util.Objects;

/**
 * Момент условного действия после выплаты: найм раньше всех приказов, затем порядок цветов.
 * @param round раунд
 * @param phase тип события
 * @param actor действующая сторона
 */
public record CalendarMoment(int round, Phase phase, Side actor) implements Comparable<CalendarMoment> {
    /** Проверяет абсолютный номер раунда. */
    public CalendarMoment {
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(actor, "actor");
        if (round < 1) {
            throw new IllegalArgumentException("Недопустимый раунд события");
        }
    }

    @Override
    public int compareTo(CalendarMoment other) {
        int result = Integer.compare(round, other.round);
        if (result == 0) {
            result = phase.compareTo(other.phase);
        }
        return result == 0 ? actor.compareTo(other.actor) : result;
    }

    /** Порядок возможных действий после общих расчётов. */
    public enum Phase {
        /** Предложение и его оплата. */
        RECRUITMENT,
        /** Движение, бои и остальные действия стороны. */
        ORDERS
    }
}
