package com.kniazkov.war.core.view;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import java.util.Objects;
import java.util.Optional;

/**
 * Свой воин, его положение и задание в одной позиции.
 * @param unit текущее состояние воина
 * @param cell клетка поля или верхняя левая клетка замка
 * @param order общий приказ отряда или пустое значение, если у воина нет задания
 */
public record OwnUnitView(Unit unit, Cell cell, Optional<MoveOrder> order) {
    /**
     * Проверяет владельца и участие воина в указанном приказе.
     * @throws IllegalArgumentException если воин нейтрален, приказ чужой или воин в него не входит
     * @throws NullPointerException если отсутствует обязательное поле
     */
    public OwnUnitView {
        Objects.requireNonNull(unit, "unit");
        Objects.requireNonNull(cell, "cell");
        Objects.requireNonNull(order, "order");
        if (!(unit.owner() instanceof Side side)) {
            throw new IllegalArgumentException("У нейтрального воина нет своей стороны");
        }
        order.ifPresent(assigned -> {
            if (assigned.issuer() != side || !assigned.members().contains(unit.id())) {
                throw new IllegalArgumentException("Приказ не относится к воину " + unit.id());
            }
        });
    }
}
