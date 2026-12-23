package com.kniazkov.war.core.production;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitType;
import java.util.Objects;

/**
 * Один ожидаемый выпуск. При прогнозе сторона сама задаёт набор известных или предполагаемых выпусков.
 *
 * @param side владелец замка
 * @param castle верхняя левая клетка замка
 * @param type подготовленный тип войск
 */
public record ReleaseRequest(Side side, Cell castle, UnitType type) {
    /**
     * Проверяет общие требования к выпуску. Доступность типа в замке проверяется при выборе заказа.
     *
     * @throws IllegalArgumentException если этот тип нельзя производить
     * @throws NullPointerException если пропущено обязательное поле
     */
    public ReleaseRequest {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(castle, "castle");
        if (type.productionTime().isEmpty()) {
            throw new IllegalArgumentException("Замки не производят " + type.code());
        }
    }
}
