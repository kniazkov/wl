package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.view.habit.HabitAction;
import com.kniazkov.war.core.view.habit.HabitContext;
import java.util.Objects;

/**
 * Наблюдаемый вид решения, который поддерживает данный ответ (P02).
 * @param action исполненное решение
 * @param context открытая ситуация
 */
public record HabitPattern(HabitAction action, HabitContext context) {
    /** Без открытого действия или ситуации наблюдение сопоставить нельзя. */
    public HabitPattern {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(context, "context");
    }
}
