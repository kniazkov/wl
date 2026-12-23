package com.kniazkov.war.core.view;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Свой полевой стек или гарнизон в одной позиции. Выделение воинов хранит интерфейс.
 * @param cell клетка поля или верхняя левая клетка замка
 * @param units все свои воины в порядке строя, включая воинов без задания
 * @param orders действующие приказы стека по одному разу в порядке назначения
 */
public record OwnStackView(Cell cell, List<Unit> units, List<MoveOrder> orders) {
    /**
     * Фиксирует состав и проверяет, что каждый воин участвует не более чем в одном приказе.
     * @throws IllegalArgumentException если нарушены состав стека, принадлежность или очерёдность приказов
     * @throws NullPointerException если отсутствует клетка, список или его элемент
     */
    public OwnStackView {
        Objects.requireNonNull(cell, "cell");
        units = List.copyOf(units);
        orders = List.copyOf(orders);
        if (units.isEmpty() || units.size() > UnitStack.CASTLE_LIMIT) {
            throw new IllegalArgumentException("Недопустимый размер стека " + units.size());
        }
        if (!(units.getFirst().owner() instanceof Side side)) {
            throw new IllegalArgumentException("У нейтрального гарнизона нет своей стороны");
        }
        Set<UnitId> available = HashSet.newHashSet(units.size());
        for (Unit unit : units) {
            if (unit.owner() != side || !available.add(unit.id())) {
                throw new IllegalArgumentException("Чужой или повторный воин в стеке " + unit.id());
            }
        }
        checkOrders(side, available, orders);
    }

    private static void checkOrders(Side side, Set<UnitId> available, List<MoveOrder> orders) {
        long previous = 0;
        for (MoveOrder order : orders) {
            if (order.issuer() != side || order.sequence() <= previous) {
                throw new IllegalArgumentException("Неверная сторона или очерёдность приказа " + order.sequence());
            }
            for (UnitId id : order.members()) {
                if (!available.remove(id)) {
                    throw new IllegalArgumentException("Воин вне стека или уже занят другим приказом " + id);
                }
            }
            previous = order.sequence();
        }
    }
}
