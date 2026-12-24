package com.kniazkov.war.core.command;

import com.kniazkov.war.core.unit.UnitId;
import java.util.Objects;
import java.util.Optional;

/**
 * Назначение последнего шага. Подтверждение возможно только для остановившегося у цели состава.
 * @param kind способ достижения цели
 * @param pursued номер преследуемого воина, если целью был отряд в поле
 * @param awaiting ожидается ли отдельный приказ у соседней цели
 */
public record OrderGoal(Kind kind, Optional<UnitId> pursued, boolean awaiting) {
    /** Обычное движение к указанному месту. */
    public static final OrderGoal TRAVEL = new OrderGoal(Kind.TRAVEL, Optional.empty(), false);

    /** Смысл последнего шага сохраняется при смене обстановки. */
    public enum Kind {
        /** Движение или подход к боевой цели. */
        TRAVEL,
        /** Подойти к кораблю, остановившись на берегу. */
        APPROACH,
        /** Сесть на корабль с соседней клетки. */
        BOARD,
        /** Сойти на указанную клетку берега. */
        LAND
    }

    /** Проверяет совместимость назначения и цели. */
    public OrderGoal {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(pursued, "pursued");
        if (pursued.isPresent() && kind != Kind.TRAVEL) {
            throw new IllegalArgumentException("Для преследования нужен обычный маршрут");
        }
        if (awaiting && (kind == Kind.BOARD || kind == Kind.LAND)) {
            throw new IllegalArgumentException("Посадка или высадка уже назначена");
        }
    }

    /**
     * Обновляет остановку у цели.
     * @param waiting нужно ли явное подтверждение следующего действия
     * @return назначение для очереди
     */
    public OrderGoal waiting(boolean waiting) {
        return awaiting == waiting ? this : new OrderGoal(kind, pursued, waiting);
    }
}
