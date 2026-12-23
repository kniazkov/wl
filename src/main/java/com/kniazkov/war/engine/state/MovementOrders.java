package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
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
    public static final MovementOrders EMPTY = new MovementOrders(0, PagedIndex.byUnit(),
            new SideIndex<>(PagedIndex.bySequence()));

    private final long lastSequence;
    private final PagedIndex<UnitId, MoveOrder> orders;
    private final SideIndex<Long, MoveOrder> bySide;

    private MovementOrders(long lastSequence, PagedIndex<UnitId, MoveOrder> orders, SideIndex<Long, MoveOrder> bySide) {
        this.lastSequence = lastSequence;
        this.orders = orders;
        this.bySide = bySide;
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

    /**
     * Выбирает только задания указанной стороны без просмотра чужих приказов.
     *
     * @param side сторона партии
     * @return неизменяемый список её приказов в порядке назначения
     */
    public List<MoveOrder> queue(Side side) {
        return bySide.values(side).sorted(Comparator.comparingLong(MoveOrder::sequence)).toList();
    }

    /**
     * Находит задания по номерам участников без обхода очереди всей стороны.
     * @param stack стек из этой позиции
     * @return каждый действующий приказ стека один раз в порядке назначения
     */
    public List<MoveOrder> forStack(UnitStack stack) {
        return forMembers(stack.members().stream());
    }

    private List<MoveOrder> forMembers(Stream<UnitId> members) {
        return inSequence(members.flatMap(id -> orderOf(id).stream()));
    }

    private static List<MoveOrder> inSequence(Stream<MoveOrder> selected) {
        TreeMap<Long, MoveOrder> sorted = new TreeMap<>();
        selected.forEach(order -> sorted.put(order.sequence(), order));
        return List.copyOf(sorted.values());
    }

    MovementOrders assign(Side side, Set<UnitId> members, List<Cell> route, WorldMap map, Deployment deployment) {
        MoveOrder order = new MoveOrder(Math.incrementExact(lastSequence), side, members, route, 0);
        validateRoute(order, map, deployment);
        MovementOrders remaining = without(order.members());
        return remaining.put(order);
    }

    private MovementOrders put(MoveOrder order) {
        return new MovementOrders(Math.max(lastSequence, order.sequence()), orders.put(order.members(), order),
                bySide.put(order.issuer(), order.sequence(), order));
    }

    MovementOrders without(Set<UnitId> members) {
        List<MoveOrder> affected = forMembers(members.stream());
        if (affected.isEmpty()) {
            return this;
        }
        PagedIndex<UnitId, MoveOrder> next = orders.remove(members);
        SideIndex<Long, MoveOrder> queues = bySide;
        for (MoveOrder order : affected) {
            Set<UnitId> rest = new HashSet<>(order.members());
            rest.removeAll(members);
            if (rest.isEmpty()) {
                queues = queues.remove(order.issuer(), order.sequence());
            } else {
                MoveOrder retained = new MoveOrder(order.sequence(), order.issuer(), rest,
                        order.route(), order.cursor());
                next = next.put(rest, retained);
                queues = queues.put(retained.issuer(), retained.sequence(), retained);
            }
        }
        return new MovementOrders(lastSequence, next, queues);
    }

    MovementOrders afterStep(MoveOrder order) {
        int cursor = order.cursor() + 1;
        if (cursor == order.route().size()) {
            return new MovementOrders(lastSequence, orders.remove(order.members()),
                    bySide.remove(order.issuer(), order.sequence()));
        }
        return put(new MoveOrder(order.sequence(), order.issuer(), order.members(), order.route(), cursor));
    }

    MovementOrders without(Side side, Set<UnitId> ids) {
        if (!bySide.groups().containsKey(side)) {
            return this;
        }
        return new MovementOrders(lastSequence, orders.remove(ids), bySide.without(side));
    }

    void validate(WorldMap map, Deployment deployment) {
        for (MoveOrder order : queue()) {
            validateRoute(order, map, deployment);
        }
    }

    private static void validateRoute(MoveOrder order, WorldMap map, Deployment deployment) {
        Cell origin = deployment.commonLocation(order.issuer(), order.members());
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
                && lastSequence == that.lastSequence && orders.equals(that.orders) && bySide.equals(that.bySide);
    }

    @Override
    public int hashCode() {
        return Objects.hash(lastSequence, orders, bySide);
    }
}
