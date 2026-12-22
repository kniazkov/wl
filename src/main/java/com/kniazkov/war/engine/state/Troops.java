package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Размещение и состав движущихся отрядов одной позиции. Каждый переход возвращает новую позицию.
 * Допустимость игрового действия и цену шага определяет исполнитель до записи результата.
 */
public final class Troops {
    private final WorldState state;
    private final Deployment deployment;
    private final MovementOrders orders;

    Troops(WorldState state) {
        this.state = state;
        deployment = state.snapshot().deployment();
        orders = state.snapshot().orders();
    }

    /**
     * Находит всех защитников независимо от заданий и выделения.
     *
     * @param cell клетка поля или любая из четырёх клеток замка
     * @return стек на месте или пустой результат, если воинов нет
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<UnitStack> stackAt(Cell cell) {
        return deployment.at(StackSite.at(state.map(), cell).origin());
    }

    /**
     * Находит клетку или замок по номеру воина.
     *
     * @param id номер воина
     * @return место воина или пустой результат, если он отсутствует на карте
     */
    public Optional<Cell> location(UnitId id) {
        return deployment.location(id);
    }

    /**
     * Выбирает действующие задания стека. Каждый приказ встречается один раз.
     *
     * @param cell клетка поля либо замка
     * @return задания в порядке назначения
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public List<MoveOrder> ordersAt(Cell cell) {
        return stackAt(cell).map(stack -> orders.forMembers(stack.members().stream())).orElse(List.of());
    }

    /**
     * Регистрирует и размещает нового воина. При отказе номер остаётся свободным.
     *
     * @param type тип войск из каталога партии
     * @param cell место выпуска
     * @return выданный номер и позиция с добавленным воином
     * @throws IllegalArgumentException если тип не подходит, места нет или корабль попал в гарнизон
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public UnitIdAllocation add(UnitType type, Cell cell) {
        UnitIdAllocation added = state.addUnit(type);
        return new UnitIdAllocation(added.id(), added.state().troops().place(added.id(), cell));
    }

    /**
     * Размещает ранее зарегистрированного воина без изменения остальных заданий.
     *
     * @param id номер воина
     * @param cell клетка размещения
     * @return позиция после размещения
     * @throws IllegalArgumentException если воин неизвестен, уже размещён или не может войти в стек
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public WorldState place(UnitId id, Cell cell) {
        StackSite site = StackSite.at(state.map(), cell);
        Deployment placed = deployment.place(id, site, state.snapshot());
        return arrival(placed, orders, Set.of(id), cell);
    }

    /**
     * Записывает отдельное задание только для выбранных воинов, в том числе при нуле очков движения.
     *
     * @param members от одного до восьми воинов одного стека
     * @param route последовательные клетки готового пути без исходной клетки
     * @return позиция с новым заданием в конце очереди
     * @throws IllegalArgumentException если выбор или последовательность шагов недопустимы
     * @throws IndexOutOfBoundsException если путь выходит за карту
     */
    public WorldState assign(Set<UnitId> members, List<Cell> route) {
        return state.withTroops(deployment, orders.assign(members, route, state.map(), deployment));
    }

    /**
     * Снимает задания выделенных воинов, сохраняя очередь и маршрут остальных участников.
     *
     * @param members выбранные воины одного стека
     * @return позиция после отмены
     * @throws IllegalArgumentException если выбор пуст, превышает восемь или захватывает разные стеки
     */
    public WorldState cancel(Set<UnitId> members) {
        Set<UnitId> selected = Set.copyOf(members);
        deployment.commonLocation(selected);
        return state.withTroops(deployment, orders.without(selected));
    }

    /**
     * Записывает один уже разрешённый шаг всей группы. По прибытии на последнюю клетку
     * обычного маршрута снимает задание. Очки движения учитываются отдельно.
     *
     * @param member номер любого участника исполняемого приказа
     * @return позиция с новым размещением и обновлённым заданием
     * @throws IllegalArgumentException если задания нет или отряд не помещается на следующей клетке
     */
    public WorldState recordStep(UnitId member) {
        MoveOrder order = orders.orderOf(member)
                .orElseThrow(() -> new IllegalArgumentException("Нет задания у воина " + member));
        StackSite site = StackSite.at(state.map(), order.nextStep());
        Deployment moved = deployment.move(order.members(), site, state.snapshot());
        return arrival(moved, orders.afterStep(order), order.members(), order.nextStep());
    }

    private WorldState arrival(Deployment placed, MovementOrders next, Set<UnitId> members, Cell cell) {
        WorldState result = state.withTroops(placed, next);
        if (state.map().objectAt(cell).filter(object -> object.type() == MapObject.Type.TEMPLE).isPresent()) {
            for (UnitId id : members) {
                result = result.withTempleVisited(id, cell);
            }
        }
        return result;
    }
}
