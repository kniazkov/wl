package com.kniazkov.war.ai.assets;

import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;

/** Общие начальные веса активов P12 и P33, без географической скидки и скрытых данных. */
public final class AssetValue {
    private AssetValue() {
    }

    /**
     * Ценность замка с его возможностями производства после срока сравнения.
     * @param tax известный налог либо принятая оценка
     * @param walls видимые стены
     * @param products доступные типы
     * @return вклад замка
     */
    public static double castle(int tax, int walls, List<UnitType> products) {
        var production = products.stream().filter(type -> type.productionTime().isPresent())
                .mapToDouble(type -> (double) type.strength() / type.productionTime().orElseThrow())
                .max().orElse(0);
        return 6 + tax / 35.0 + walls / 2.0 + production;
    }

    /**
     * Дополнительные возможности рыцаря, сверх собственной силы.
     * @param type тип бойца
     * @param bonuses ценность известных бонусов
     * @return дополнительные очки H
     */
    public static int knight(UnitType type, int bonuses) {
        return type.canCarryBonuses() ? 2 + bonuses : 0;
    }

    /**
     * Цена уже подготовленной доли известного заказа с учётом фактического ускорения.
     * @param order известный заказ
     * @return стоимость прогресса до выпуска
     */
    public static double progress(ProductionOrder order) {
        return (double) order.type().strength() * order.spentRounds()
                / (order.spentRounds() + order.remainingRounds());
    }
}
