package com.kniazkov.war.core.command;

import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Set;

/**
 * Отменяет задания на движение только у выбранных воинов, даже если они идут по разным маршрутам.
 * Принадлежность воинов одному своему стеку ядро проверяет в момент исполнения.
 *
 * @param units номера выбранных воинов в произвольном порядке
 */
public record CancelOrder(Set<UnitId> units) implements Command {
    /**
     * Сохраняет выбор независимо от последующих изменений выделения.
     *
     * @throws NullPointerException если отсутствует множество или один из номеров
     * @throws IllegalArgumentException если никто не выбран или превышен предел выделения
     */
    public CancelOrder {
        units = Set.copyOf(units);
        if (units.isEmpty() || units.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимое число выбранных воинов " + units.size());
        }
    }
}
