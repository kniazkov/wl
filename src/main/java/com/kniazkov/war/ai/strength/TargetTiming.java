package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import java.util.Comparator;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Результат P07 для одного замка участника партии.
 * @param castle место замка
 * @param owner сторона, которой он принадлежит
 * @param round число раундов до оплаты штурма, пустое значение при отсутствии пути
 */
public record TargetTiming(Cell castle, Side owner, OptionalInt round) {
    static final Comparator<TargetTiming> ORDER = Comparator
            .comparingInt((TargetTiming value) -> value.round().orElseThrow())
            .thenComparing(TargetTiming::owner).thenComparing(TargetTiming::castle, Cell.ROW_ORDER);

    /** Проверяет срок; бесконечное ожидание представлено пустым контейнером. */
    public TargetTiming {
        Objects.requireNonNull(castle, "castle");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(round, "round");
        if (round.isPresent() && round.getAsInt() < 0) {
            throw new IllegalArgumentException("Отрицательный срок штурма");
        }
    }
}
