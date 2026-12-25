package com.kniazkov.war.core.view.habit;

import com.kniazkov.war.core.side.Side;
import java.util.Comparator;
import java.util.Objects;

/**
 * Открытое решение соперника. Одинаковые решения одного раунда можно хранить счётчиком.
 * @param opponent цвет действующей стороны
 * @param action наблюдавшееся исполненное действие
 * @param context открытая ситуация
 * @param round раунд исполнения решения
 */
public record Observation(Side opponent, HabitAction action, HabitContext context, int round) {
    /** Порядок записи и суммирования независим от порядка обхода хеш-таблицы. */
    public static final Comparator<Observation> ORDER = Comparator.comparing(Observation::opponent)
            .thenComparing(Observation::action).thenComparing(Observation::context)
            .thenComparingInt(Observation::round);

    /** Проверяет согласованность классификации и раунда. */
    public Observation {
        Objects.requireNonNull(opponent, "opponent");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(context, "context");
        boolean valid = switch (action) {
            case ASSAULT -> context == HabitContext.CASTLE;
            case ATTACK -> context == HabitContext.FIELD;
            case EXPLORE -> context == HabitContext.RUINS;
            case RETREAT -> context == HabitContext.CASTLE || context == HabitContext.FIELD;
            case MARCH -> context == HabitContext.TRAVEL;
        };
        if (round < 1 || !valid) {
            throw new IllegalArgumentException("Неверное наблюдение");
        }
    }
}
