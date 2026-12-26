package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.economy.SideEconomy;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import java.util.Map;

/**
 * Явные допущения для чужой стороны, отсутствующие в осмотре.
 * @param economy условная казна и блокировка
 * @param orders предполагаемые текущие заказы, остальные считаются остановленными
 */
public record ForeignBudget(SideEconomy economy, Map<Cell, ProductionOrder> orders) {
    /** Фиксирует предполагаемые заказы. */
    public ForeignBudget {
        orders = Map.copyOf(orders);
        if (economy.productionBlocked() && !orders.isEmpty()) {
            throw new IllegalArgumentException("При блокировке не бывает действующих заказов");
        }
    }
}
