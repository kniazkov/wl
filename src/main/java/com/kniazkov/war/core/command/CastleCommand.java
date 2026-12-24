package com.kniazkov.war.core.command;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;
import java.util.Optional;

/** Управление своим замком во время хода или сразу после захвата. */
public sealed interface CastleCommand extends Command {
    /**
     * Запрашивает изменение заказа в текущей позиции.
     * @param castle любая клетка замка
     * @param product тип войск или пустое значение для остановки
     * @param confirmed согласие потерять уже затраченные раунды
     */
    record Production(Cell castle, Optional<UnitType> product, boolean confirmed) implements CastleCommand {
        /** Проверяет обязательные поля заказа. */
        public Production {
            Objects.requireNonNull(castle, "castle");
            Objects.requireNonNull(product, "product");
        }
    }

    /**
     * Повышает защиту на один уровень.
     * @param castle любая клетка замка
     */
    record Upgrade(Cell castle) implements CastleCommand {
        /** Проверяет наличие цели. */
        public Upgrade {
            Objects.requireNonNull(castle, "castle");
        }
    }

    /** Возврат к приказам после управления захваченным замком. */
    enum Close implements CastleCommand {
        /** Закрыть обязательное окно. */
        INSTANCE
    }
}
