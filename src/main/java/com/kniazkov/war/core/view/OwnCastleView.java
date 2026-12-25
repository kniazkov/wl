package com.kniazkov.war.core.view;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.Fortification;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Сведения о своём замке, доступные владельцу на любом этапе раунда.
 * @param castle верхняя левая клетка замка
 * @param tax налог в золотых за раунд
 * @param walls текущий уровень укреплений и последняя покупка
 * @param products доступные типы войск в порядке карточек
 * @param order текущий заказ с прогрессом или пустое значение при остановленном производстве
 * @param productionBlocked запрещены ли новые заказы после дезертирства
 * @see Inspection#ownStack(Cell)
 */
public record OwnCastleView(Cell castle, int tax, Fortification walls, List<UnitType> products,
                            Optional<ProductionOrder> order, boolean productionBlocked) {
    /**
     * Фиксирует список производства и проверяет соответствие заказа возможностям замка.
     * @throws IllegalArgumentException если заказанного типа нет в списке производства
     * @throws NullPointerException если отсутствует обязательное поле или тип войск
     */
    public OwnCastleView {
        Objects.requireNonNull(castle, "castle");
        Objects.requireNonNull(walls, "walls");
        products = List.copyOf(products);
        Objects.requireNonNull(order, "order");
        if (order.isPresent() && !products.contains(order.orElseThrow().type())) {
            throw new IllegalArgumentException("Замок не производит заказанный тип войск");
        }
    }

    /** {@return текущий уровень укреплений} */
    public int fortification() {
        return walls.level();
    }
}
