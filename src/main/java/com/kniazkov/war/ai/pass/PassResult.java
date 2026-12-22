package com.kniazkov.war.ai.pass;

import com.kniazkov.war.core.view.PositionKey;
import java.util.Objects;
import java.util.Optional;

/**
 * Выдаёт результат прохода только для той позиции, на которой он рассчитан.
 *
 * @param <R> тип неизменяемого результата
 */
public final class PassResult<R> {
    private final PositionKey position;
    private final R value;

    PassResult(PositionKey position, R value) {
        this.position = Objects.requireNonNull(position, "position");
        this.value = Objects.requireNonNull(value, "value");
    }

    /**
     * Сверяет сеанс, версию позиции и наблюдателя перед использованием ответа.
     * Правомерность самого приказа отдельно проверяет игровое ядро.
     *
     * @param current актуальный ключ наблюдателя
     * @return ответ или пустой контейнер, если он относится к другой позиции или стороне
     */
    public Optional<R> valueFor(PositionKey current) {
        return position.equals(Objects.requireNonNull(current, "current"))
                ? Optional.of(value) : Optional.empty();
    }
}
