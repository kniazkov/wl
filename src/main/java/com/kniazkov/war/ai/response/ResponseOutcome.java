package com.kniazkov.war.ai.response;

import com.kniazkov.war.core.side.Side;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Один непосредственный исход хода действующей стороны до вычитания общей базы.
 * @param probability условная вероятность исхода
 * @param changes изменения стоимости активов всех затронутых действующих цветов
 * @param end результат для отвечающей стороны
 */
public record ResponseOutcome(BigDecimal probability, Map<Side, Double> changes, End end) {
    /** Фиксирует изменения; отсутствующее и явно нулевое изменение равнозначны. */
    public ResponseOutcome {
        Objects.requireNonNull(probability, "probability");
        Objects.requireNonNull(end, "end");
        probability = probability.stripTrailingZeros();
        if (probability.signum() < 0 || probability.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Недопустимая вероятность исхода");
        }
        var nonzero = new EnumMap<Side, Double>(Side.class);
        changes.forEach((side, change) -> {
            if (!Double.isFinite(change)) {
                throw new IllegalArgumentException("Неконечное изменение стоимости");
            }
            if (change != 0) {
                nonzero.put(side, change);
            }
        });
        changes = Map.copyOf(nonzero);
    }

    /**
     * Возвращает изменение активов указанного цвета.
     * @param side цвет исходной позиции
     * @return изменение или ноль
     */
    public double change(Side side) {
        return changes.getOrDefault(side, 0.0);
    }

    /** Признак завершения партии для действующей стороны. */
    public enum End {
        /** Партия продолжается. */
        CONTINUES,
        /** Отвечающая сторона побеждает. */
        WINS,
        /** Отвечающая сторона выбывает. */
        LOSES
    }
}
