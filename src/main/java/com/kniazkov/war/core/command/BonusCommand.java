package com.kniazkov.war.core.command;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;
import java.util.Set;

/** Перенос вещей и ответы на обязательное предложение подбора. */
public sealed interface BonusCommand extends Command {
    /** Ответ без указания отдельных вещей. */
    enum Answer implements BonusCommand {
        /** Передать всё единственному рыцарю и закрыть окно. */
        TAKE_ALL,
        /** Оставить вещи на месте и закрыть окно. */
        CLOSE
    }

    /** Направление относительно рыцаря. */
    enum Direction {
        /** Забрать из мешка. */
        PICK_UP,
        /** Положить в мешок. */
        DROP
    }

    /**
     * Переносит отмеченные экземпляры за одно действие. Клетку определяет положение рыцаря.
     * @param knight номер своего рыцаря
     * @param direction направление переноса
     * @param indices позиции в исходном списке текущей версии, начиная с нуля
     */
    record Transfer(UnitId knight, Direction direction, Set<Integer> indices) implements BonusCommand {
        /** Сохраняет непустой набор индексов, включая отдельные экземпляры одинаковых вещей. */
        public Transfer {
            Objects.requireNonNull(knight, "knight");
            Objects.requireNonNull(direction, "direction");
            indices = Set.copyOf(indices);
            if (indices.isEmpty() || indices.stream().anyMatch(index -> index < 0)) {
                throw new IllegalArgumentException("Нужны номера выбранных вещей");
            }
        }
    }
}
