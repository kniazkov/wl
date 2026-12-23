package com.kniazkov.war.engine.random;

import java.util.Objects;

/**
 * Итог одного расчёта вместе с состоянием случайных последовательностей для следующего действия.
 *
 * @param <T> тип результата
 * @param value вычисленное значение
 * @param random состояние после всех розыгрышей этого действия
 */
public record RandomResult<T>(T value, GameRandom random) {
    /** Проверяет, что обе части результата присутствуют. */
    public RandomResult {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(random, "random");
    }
}
