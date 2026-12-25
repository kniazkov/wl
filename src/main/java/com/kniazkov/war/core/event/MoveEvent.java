package com.kniazkov.war.core.event;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;

/** Видимые всем события одной команды. Содержат только пройденный путь и исход столкновения. */
public sealed interface MoveEvent {
    /** {@return цвет действующей стороны} */
    Side side();

    /**
     * Завершённый участок пути до остановки.
     * @param side сторона
     * @param origin исходная клетка
     * @param units открытые типы двигавшихся воинов по порядку строя
     * @param steps фактические шаги по порядку, без исходной клетки
     */
    record Walk(Side side, Cell origin, List<UnitType> units, List<Cell> steps) implements MoveEvent {
        /** Фиксирует непустой путь. */
        public Walk {
            units = List.copyOf(units);
            steps = List.copyOf(steps);
            if (steps.isEmpty() || units.isEmpty()) {
                throw new IllegalArgumentException("Для показа нужны воины и пройденный путь");
            }
        }
    }

    /**
     * Результат столкновения без сведений о вещах, награде и закрытых характеристиках воинов.
     * @param side атакующая сторона
     * @param target место события
     * @param ruins обследование руин
     * @param success достигнута ли цель
     * @param attackers потери атакующих
     * @param defenders потери обороняющихся
     */
    record Fight(Side side, Cell target, boolean ruins, boolean success,
                 int attackers, int defenders) implements MoveEvent {
    }
}
