package com.kniazkov.war.ai.response;

/**
 * Числовой результат оценивания одного ответа для действующей стороны.
 * @param mean среднее значение M
 * @param shortage средний недобор R
 */
public record ResponseScore(double mean, double shortage) {
    /** Проверяет допустимость числового результата. */
    public ResponseScore {
        if (!Double.isFinite(mean) || !Double.isFinite(shortage) || shortage < 0) {
            throw new IllegalArgumentException("Некорректные показатели ответа");
        }
    }

    /** {@return оценка z для усреднённого характера k=0,5, без чтения характера игрока} */
    public double value() {
        return mean - 0.5 * shortage;
    }
}
