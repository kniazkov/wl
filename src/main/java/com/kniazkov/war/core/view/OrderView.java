package com.kniazkov.war.core.view;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import java.util.Objects;

/**
 * Собственный приказ на движение и текущее положение отряда в одной позиции.
 * @param origin клетка отряда в поле или верхняя левая клетка замка
 * @param order действующий приказ, общий для всех участников отряда
 */
public record OrderView(Cell origin, MoveOrder order) {
    /**
     * Проверяет наличие обоих полей записи.
     * @throws NullPointerException если отсутствует клетка или приказ
     */
    public OrderView {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(order, "order");
    }
}
