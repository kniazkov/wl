package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.stack.UnitStack;
import java.util.Objects;

/**
 * Общедоступная отметка стека без номеров, характеристик и приказов воинов.
 *
 * @param origin клетка поля или верхняя левая клетка замка
 * @param owner владелец стека, включая нейтрального владельца гарнизона
 * @param size число всех участников, включая корабли и пассажиров
 * @param garrison признак гарнизона для размещения отметки в центре замка
 */
public record StackMarker(Cell origin, Owner owner, int size, boolean garrison) {
    /**
     * Проверяет размер стека и место нейтральных защитников.
     * @throws NullPointerException если нет клетки или владельца
     * @throws IllegalArgumentException если стек пуст, превышена вместимость или нейтральный стек вне замка
     */
    public StackMarker {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(owner, "owner");
        if (size < 1 || size > (garrison ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT)) {
            throw new IllegalArgumentException("Недопустимый размер стека " + size);
        }
        if (!garrison && owner == Owner.NEUTRAL) {
            throw new IllegalArgumentException("Нейтральный стек вне замка");
        }
    }
}
