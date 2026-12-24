package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Действующие задания снимка. У каждого участника есть ссылка на один общий приказ своей группы.
 * Воинов без задания в индексе нет. Номер назначения задаёт порядок в очереди одной стороны.
 */
public final class MovementOrders {
    /** Очередь до первого приказа. */
    public static final MovementOrders EMPTY = new MovementOrders(OrderCounters.EMPTY, PagedIndex.byUnit(),
            new SideIndex<>(PagedIndex.bySequence()));

    private static final Comparator<MoveOrder> BY_SIDE_AND_SEQUENCE = Comparator.comparing(MoveOrder::issuer)
            .thenComparingLong(MoveOrder::sequence);

    private final OrderCounters counters;
    private final PagedIndex<UnitId, MoveOrder> orders;
    private final SideIndex<Long, MoveOrder> bySide;

    private MovementOrders(OrderCounters counters, PagedIndex<UnitId, MoveOrder> orders,
                           SideIndex<Long, MoveOrder> bySide) {
        this.counters = counters;
        this.orders = orders;
        this.bySide = bySide;
    }

    /**
     * Восстанавливает обе очереди ссылок на одни и те же приказы.
     * @param saved действующие приказы
     * @param last последние выданные номера всех цветов, включая отменённые задания
     * @return задания для проверки вместе с картой и размещением
     * @throws IllegalArgumentException если воин или номер назначения встречается повторно
     */
    public static MovementOrders restore(List<MoveOrder> saved, Map<Side, Long> last) {
        var counts = new OrderCounters(last);
        var members = new HashMap<UnitId, MoveOrder>();
        var queues = new EnumMap<Side, Map<Long, MoveOrder>>(Side.class);
        for (MoveOrder order : saved) {
            var queue = queues.computeIfAbsent(order.issuer(), ignored -> new HashMap<>());
            if (queue.put(order.sequence(), order) != null || order.sequence() > counts.last(order.issuer())) {
                throw new IllegalArgumentException("Неверный номер приказа " + order.sequence());
            }
            for (UnitId id : order.members()) {
                if (members.put(id, order) != null) {
                    throw new IllegalArgumentException("У воина несколько приказов " + id);
                }
            }
        }
        return new MovementOrders(counts, EMPTY.orders.rebuild(members), EMPTY.bySide.rebuild(queues));
    }

    /**
     * Учитывает все назначения стороны, включая отменённые и завершённые задания.
     * @param side сторона партии
     * @return последний выданный ей номер или ноль до первого приказа
     */
    public long lastSequence(Side side) {
        return counters.last(side);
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

    /** {@return все задания по одному разу в порядке ходов сторон, внутри стороны в порядке назначения} */
    public List<MoveOrder> queue() {
        return bySide.groups().values().stream()
                .flatMap(PagedIndex::values)
                .sorted(BY_SIDE_AND_SEQUENCE)
                .toList();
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

    /**
     * Находит задание по номеру в очереди одной стороны.
     * @param side владелец маршрута
     * @param sequence номер назначения
     * @return актуальный состав задания, если оно ещё действует
     */
    public Optional<MoveOrder> number(Side side, long sequence) {
        return bySide.index(side).find(sequence);
    }

    /**
     * Находит единственное предложение выполнить действие у цели.
     * @param side владелец маршрута
     * @return приказ в фокусе или пустое значение
     */
    public Optional<MoveOrder> awaiting(Side side) {
        return bySide.values(side).filter(order -> order.goal().awaiting()).findFirst();
    }

    private List<MoveOrder> forMembers(Stream<UnitId> members) {
        var selected = new TreeSet<>(BY_SIDE_AND_SEQUENCE);
        members.forEach(id -> orderOf(id).ifPresent(selected::add));
        return List.copyOf(selected);
    }

    MovementOrders assign(Side side, Set<UnitId> members, List<Cell> route, WorldMap map, Deployment deployment) {
        OrderCounters next = counters.next(side);
        MoveOrder order = new MoveOrder(next.last(side), side, members, route, 0);
        validateRoute(order, map, deployment);
        return without(order.members()).put(order, next);
    }

    MovementOrders replace(MoveOrder order, Set<UnitId> members, List<Cell> route, OrderGoal goal,
                           WorldMap map, Deployment deployment) {
        if (orderOf(order.members().iterator().next()).filter(order::equals).isEmpty()
                || !members.containsAll(order.members())) {
            throw new IllegalArgumentException("Задание изменилось");
        }
        var replacement = new MoveOrder(order.sequence(), order.issuer(), members, route, 0, goal);
        validateRoute(replacement, map, deployment);
        return replacement.equals(order) ? this : put(replacement, counters);
    }

    private MovementOrders put(MoveOrder order, OrderCounters updated) {
        return new MovementOrders(updated, orders.put(order.members(), order),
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
                        order.route(), order.cursor(), order.goal().waiting(false));
                next = next.put(rest, retained);
                queues = queues.put(retained.issuer(), retained.sequence(), retained);
            }
        }
        return new MovementOrders(counters, next, queues);
    }

    MovementOrders afterStep(MoveOrder order) {
        int cursor = order.cursor() + 1;
        if (cursor == order.route().size()) {
            return new MovementOrders(counters, orders.remove(order.members()),
                    bySide.remove(order.issuer(), order.sequence()));
        }
        var advanced = new MoveOrder(order.sequence(), order.issuer(), order.members(), order.route(),
                cursor, order.goal());
        return put(advanced, counters);
    }

    MovementOrders without(Side side, Set<UnitId> ids) {
        if (!bySide.groups().containsKey(side)) {
            return this;
        }
        return new MovementOrders(counters, orders.remove(ids), bySide.without(side));
    }

    void validate(WorldMap map, Deployment deployment) {
        var focused = EnumSet.noneOf(Side.class);
        for (MoveOrder order : queue()) {
            if (order.goal().awaiting() && !focused.add(order.issuer())) {
                throw new IllegalArgumentException("Для одной стороны открыто несколько подтверждений");
            }
            if (order.sequence() > lastSequence(order.issuer())) {
                throw new IllegalArgumentException("Номер приказа превышает счётчик стороны " + order.issuer());
            }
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
                && counters.equals(that.counters) && orders.equals(that.orders) && bySide.equals(that.bySide);
    }

    @Override
    public int hashCode() {
        return Objects.hash(counters, orders, bySide);
    }
}
