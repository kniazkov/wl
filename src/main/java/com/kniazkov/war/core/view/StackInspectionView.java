package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Objects;

/**
 * Видимый состав вражеского стека вне замка. На воде корабли и пассажиры входят в один список.
 * @param cell клетка стека
 * @param owner сторона, которой принадлежат все участники
 * @param types тип каждого участника в порядке строя с сохранением повторов
 */
public record StackInspectionView(Cell cell, Side owner, List<UnitType> types) {
    /**
     * Фиксирует состав без номеров, личных характеристик и заданий воинов.
     * @throws IllegalArgumentException если стек пуст или превышена вместимость клетки
     * @throws NullPointerException если отсутствует клетка, владелец, список или тип воина
     */
    public StackInspectionView {
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(owner, "owner");
        types = List.copyOf(types);
        if (types.isEmpty() || types.size() > UnitStack.FIELD_LIMIT) {
            throw new IllegalArgumentException("Недопустимый размер полевого стека " + types.size());
        }
    }
}
