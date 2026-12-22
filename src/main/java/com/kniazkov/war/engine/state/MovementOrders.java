package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Действующие задания снимка. У каждого участника есть ссылка на один общий приказ своей группы.
 * Воинов без задания в индексе нет. Номер назначения задаёт порядок очереди.
 */
public final class MovementOrders {
    /** Очередь до первого приказа. */
    public static final MovementOrders EMPTY = new MovementOrders(0, PagedIndex.byUnit());

    private final long lastSequence;
    private final PagedIndex<UnitId, MoveOrder> orders;

    private MovementOrders(long lastSequence, PagedIndex<UnitId, MoveOrder> orders) {
        this.lastSequence = lastSequence;
        this.orders = orders;
    }

    /** {@return номер последнего назначения, включая отменённые и завершённые задания} */
    public long lastSequence() {
        return lastSequence;
    }

    /**
     * Возвращает задание по номеру любого его участника.
     *
     * @param id номер воина
     * @return общий приказ отряда или пустой результат для воина без задания
     */
    public Optional<MoveOrder> orderOf(UnitId id) {
        return orders.find(id);
    }

    /** {@return все задания по одному разу в порядке назначения до учёта приоритетов транспорта} */
    public List<MoveOrder> queue() {
        return inSequence(orders.values());
    }

    List<MoveOrder> forMembers(Stream<UnitId> members) {
        return inSequence(members.flatMap(id -> orderOf(id).stream()));
    }

    private static List<MoveOrder> inSequence(Stream<MoveOrder> selected) {
        TreeMap<Long, MoveOrder> sorted = new TreeMap<>();
        selected.forEach(order -> sorted.put(order.sequence(), order));
        return List.copyOf(sorted.values());
    }

    MovementOrders assign(Set<UnitId> members, List<Cell> route, WorldMap map, Deployment deployment) {
        MoveOrder order = new MoveOrder(Math.incrementExact(lastSequence), members, route, 0);
        validateRoute(order, map, deployment);
        MovementOrders remaining = without(order.members());
        return new MovementOrders(order.sequence(), remaining.orders.put(order.members(), order));
    }

    MovementOrders without(Set<UnitId> members) {
        List<MoveOrder> affected = forMembers(members.stream());
        if (affected.isEmpty()) {
            return this;
        }
        PagedIndex<UnitId, MoveOrder> next = orders.remove(members);
        for (MoveOrder order : affected) {
            Set<UnitId> rest = new HashSet<>(order.members());
            rest.removeAll(members);
            if (!rest.isEmpty()) {
                MoveOrder retained = new MoveOrder(order.sequence(), rest, order.route(), order.cursor());
                next = next.put(rest, retained);
            }
        }
        return new MovementOrders(lastSequence, next);
    }

    MovementOrders afterStep(MoveOrder order) {
        int cursor = order.cursor() + 1;
        if (cursor == order.route().size()) {
            return new MovementOrders(lastSequence, orders.remove(order.members()));
        }
        MoveOrder moved = new MoveOrder(order.sequence(), order.members(), order.route(), cursor);
        return new MovementOrders(lastSequence, orders.put(moved.members(), moved));
    }

    void validate(WorldMap map, Deployment deployment) {
        for (MoveOrder order : queue()) {
            validateRoute(order, map, deployment);
        }
    }

    private static void validateRoute(MoveOrder order, WorldMap map, Deployment deployment) {
        Cell origin = deployment.commonLocation(order.members());
        StackSite previous = StackSite.at(map, origin);
        if (order.cursor() > 0 && !StackSite.at(map, order.route().get(order.cursor() - 1)).equals(previous)) {
            throw new IllegalArgumentException("Положение отряда не совпадает с пройденным шагом");
        }
        for (int index = order.cursor(); index < order.route().size(); index++) {
            StackSite next = StackSite.at(map, order.route().get(index));
            if (!previous.adjacentTo(next)) {
                throw new IllegalArgumentException("Недопустимый шаг от " + previous.origin() + " до " + next.origin());
            }
            previous = next;
        }
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MovementOrders that
                && lastSequence == that.lastSequence && orders.equals(that.orders);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lastSequence, orders);
    }
}
