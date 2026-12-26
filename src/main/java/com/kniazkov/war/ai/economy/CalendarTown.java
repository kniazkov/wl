package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Optional;

/**
 * Известный замок в конкретной ветви, с налогом и заказом.
 * @param cell верхняя левая клетка
 * @param owner владелец на этот момент
 * @param tax известный или оценённый доход
 * @param estimatedTax используется ли средний налог вместо неизвестного
 * @param products видимый набор выпуска
 * @param order текущий заказ в модели
 */
public record CalendarTown(Cell cell, Owner owner, int tax, boolean estimatedTax, List<UnitType> products,
                           Optional<ProductionOrder> order) {
    /** Фиксирует возможности производства. */
    public CalendarTown {
        products = List.copyOf(products);
    }

    CalendarTown withOrder(Optional<ProductionOrder> next) {
        return new CalendarTown(cell, owner, tax, estimatedTax, products, next);
    }

    CalendarTown captured(Owner next) {
        return owner == next ? this : new CalendarTown(cell, next, tax, estimatedTax, products, Optional.empty());
    }
}
