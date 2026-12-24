package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Управление собственным замком в текущей позиции. Состав данных одинаков при ручном
 * открытии и после захвата. Способ открытия и незавершённый выбор игрока здесь не хранятся.
 * @param castle верхняя левая клетка
 * @param products типы войск в порядке карточек
 * @param order текущий заказ или «Без производства»
 * @param productionBlocked действует ли запрет на новые заказы после дезертирства
 * @param tax доход за раунд
 * @param fortification уровень укреплений
 * @param upgradeCost цена улучшения, если оно доступно в этом раунде независимо от остатка золота
 * @param gold текущая казна владельца
 */
public record CastleProductionView(Cell castle, List<UnitType> products, Optional<ProductionOrder> order,
                                   boolean productionBlocked, int tax, int fortification,
                                   OptionalInt upgradeCost, long gold) implements PendingDecision {
    /** Фиксирует список доступных типов независимо от последующих решений. */
    public CastleProductionView {
        Objects.requireNonNull(castle, "castle");
        products = List.copyOf(products);
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(upgradeCost, "upgradeCost");
    }

    /** {@return можно ли сейчас оплатить следующий уровень укреплений} */
    public boolean canUpgrade() {
        return upgradeCost.isPresent() && gold >= upgradeCost.getAsInt();
    }
}
