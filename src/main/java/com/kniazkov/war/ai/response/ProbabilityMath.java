package com.kniazkov.war.ai.response;

import java.math.BigDecimal;
import java.math.MathContext;

/** Десятичные веса с ненулевым представлением даже очень малой вероятности. */
final class ProbabilityMath {
    static final MathContext PRECISION = MathContext.DECIMAL128;
    static final BigDecimal PRIOR = BigDecimal.valueOf(4);

    private ProbabilityMath() {
    }

    static BigDecimal weight(double score, double best) {
        double exponent = (best - score) / 10.0;
        // Целая часть через BigDecimal: double обнулил бы вероятность при разнице > 10740.
        // Дробная часть ограничена одним и вычисляется воспроизводимо.
        if (!Double.isFinite(exponent) || exponent < 0 || exponent > 999_999_999) {
            throw new IllegalArgumentException("Недопустимый диапазон игровых оценок");
        }
        int whole = (int) exponent;
        var fraction = BigDecimal.valueOf(StrictMath.pow(2, whole - exponent));
        return fraction.divide(BigDecimal.valueOf(2).pow(whole, PRECISION), PRECISION);
    }

    static BigDecimal add(BigDecimal first, BigDecimal second) {
        // Не выравниваем миллионы разрядов при сложении 1 и веса очень далёкого ответа.
        // Сам малый вес остаётся самостоятельным BigDecimal и не теряется в его строке.
        return first.add(second, PRECISION);
    }

    static BigDecimal divide(BigDecimal value, BigDecimal total) {
        return value.divide(total, PRECISION).stripTrailingZeros();
    }
}
