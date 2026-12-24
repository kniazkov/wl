package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.command.OrderGoal;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Изменения размещения и очереди после проверки условий движения. */
public final class March {
    private final WorldState world;
    private final Deployment deployment;
    private final MovementOrders orders;

    /**
     * Привязывает операции к одной позиции.
     * @param world состояние до шага
     */
    public March(WorldState world) {
        this.world = world;
        deployment = world.snapshot().deployment();
        orders = world.snapshot().orders();
    }

    /**
     * Проверяет всё выделение.
     * @param side отправитель
     * @param members состав
     * @return общая клетка своих воинов при допустимом выборе
     */
    public Optional<Cell> origin(Side side, Set<UnitId> members) {
        return deployment.selectedLocation(side, members);
    }

    /**
     * Назначает маршрут с новым номером.
     * @param side отправитель
     * @param members выбранные воины
     * @param path маршрут до цели
     * @param goal назначение последнего шага
     * @return позиция с приказом
     */
    public WorldState assign(Side side, Set<UnitId> members, List<Cell> path, OrderGoal goal) {
        var assigned = orders.assign(side, members, path, world.map(), deployment);
        var order = assigned.orderOf(members.iterator().next()).orElseThrow();
        return world.withTroops(deployment, assigned.replace(order, members, path, goal, world.map(), deployment));
    }

    /**
     * Меняет оставшийся путь без перестановки в очереди.
     * @param order действующий приказ
     * @param path путь с текущего места
     * @param goal назначение и признак остановки
     * @return обновлённая позиция
     */
    public WorldState redirect(MoveOrder order, List<Cell> path, OrderGoal goal) {
        if (order.goal().equals(goal) && order.route().subList(order.cursor(), order.route().size()).equals(path)) {
            return world;
        }
        var updated = orders.replace(order, order.members(), path, goal, world.map(), deployment);
        return world.withTroops(deployment, updated);
    }

    /**
     * Добавляет уже прибывших пассажиров к рейсу.
     * @param voyage задание корабля
     * @param passengers воины без задания на той же клетке
     * @return позиция с общим приказом
     */
    public WorldState board(MoveOrder voyage, Set<UnitId> passengers) {
        var members = new HashSet<>(voyage.members());
        if (passengers.stream().anyMatch(id -> orders.orderOf(id).isPresent())) {
            throw new IllegalArgumentException("У пассажира осталось другое задание");
        }
        members.addAll(passengers);
        var path = voyage.route().subList(voyage.cursor(), voyage.route().size());
        var next = orders.replace(voyage, members, path, voyage.goal().waiting(false), world.map(), deployment);
        return world.withTroops(deployment, next);
    }

    /**
     * Занимает соседнюю клетку после боя или отступления. Старые приказы участников завершаются.
     * @param side владелец
     * @param members выжившие
     * @param target место прибытия
     * @return позиция с учётом посещения объектов
     */
    public WorldState arrive(Side side, Set<UnitId> members, Cell target) {
        if (members.isEmpty()) {
            return world;
        }
        var site = StackSite.at(world.map(), target);
        if (!StackSite.at(world.map(), deployment.commonLocation(side, members)).adjacentTo(site)) {
            throw new IllegalArgumentException("Требуется соседняя клетка");
        }
        var placed = deployment.move(side, members, site, world.snapshot());
        return world.troops().arrival(placed, orders.without(members), members, target);
    }

    /**
     * Освобождает место до определения клетки отступления. Позиция промежуточная.
     * @param id спасённый рыцарь
     * @return мир до расстановки победителей
     */
    public WorldState detach(UnitId id) {
        deployment.requireLocation(id);
        return world.withTroops(deployment.remove(id), orders.without(Set.of(id)));
    }

    /**
     * Оставляет на месте боя мешок рыцаря, которому некуда отступить.
     * @param id снятый с клетки защитник
     * @param site место боя
     * @return позиция после гибели
     */
    public WorldState lose(UnitId id, Cell site) {
        if (deployment.location(id).isPresent()) {
            throw new IllegalStateException("Отступивший рыцарь уже размещён");
        }
        return world.withSnapshot(world.snapshot().withoutUnit(id, world.map(), Optional.of(site)));
    }
}
