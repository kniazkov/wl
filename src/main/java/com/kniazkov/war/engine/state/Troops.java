package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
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
     * Находит владельца замка независимо от гарнизона, а в поле владельца стека.
     *
     * @param cell клетка карты
     * @return владелец, включая {@link Owner#NEUTRAL} для нейтрального замка, либо пустой результат в пустом поле
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<Owner> ownerAt(Cell cell) {
        return deployment.ownerAt(StackSite.at(state.map(), cell));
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
     * @param owner владелец воина
     * @param cell место выпуска
     * @return выданный номер и позиция с добавленным воином
     * @throws IllegalArgumentException если тип или владелец не подходит для выбранного места либо стек заполнен
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public UnitIdAllocation add(UnitType type, Owner owner, Cell cell) {
        UnitIdAllocation added = state.addUnit(type, owner);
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
     * @param side сторона, отдающая приказ
     * @param members от одного до восьми воинов одного своего стека
     * @param route последовательные клетки готового пути без исходной клетки
     * @return позиция с новым заданием в конце очереди
     * @throws IllegalArgumentException если выбор или последовательность шагов недопустимы
     * @throws IndexOutOfBoundsException если путь выходит за карту
     */
    public WorldState assign(Side side, Set<UnitId> members, List<Cell> route) {
        return state.withTroops(deployment, orders.assign(side, members, route, state.map(), deployment));
    }

    /**
     * Снимает задания выделенных воинов, сохраняя очередь и маршрут остальных участников.
     *
     * @param side сторона, отменяющая задание
     * @param members выбранные воины одного своего стека
     * @return позиция после отмены
     * @throws IllegalArgumentException если выбраны чужие воины, больше восьми, никто или разные стеки
     */
    public WorldState cancel(Side side, Set<UnitId> members) {
        Set<UnitId> selected = Set.copyOf(members);
        deployment.commonLocation(side, selected);
        return state.withTroops(deployment, orders.without(selected));
    }

    /**
     * Записывает один уже разрешённый шаг всей группы. По прибытии на последнюю клетку
     * обычного маршрута снимает задание. Очки движения учитываются отдельно.
     *
     * @param side сторона, продолжающая движение
     * @param member номер любого участника исполняемого приказа
     * @return позиция с новым размещением и обновлённым заданием
     * @throws IllegalArgumentException если своего задания нет или следующий стек нельзя сформировать
     */
    public WorldState recordStep(Side side, UnitId member) {
        MoveOrder order = orders.orderOf(member)
                .filter(active -> active.issuer() == side)
                .orElseThrow(() -> new IllegalArgumentException("Нет своего задания у воина " + member));
        StackSite site = StackSite.at(state.map(), order.nextStep());
        Deployment moved = deployment.move(side, order.members(), site, state.snapshot());
        return arrival(moved, orders.afterStep(order), order.members(), order.nextStep());
    }

    /**
     * Записывает потерю после расчёта боя. Бонусы погибшего остаются на месте сражения,
     * даже если он атаковал с соседней клетки. На воде без моста и в горах они пропадают.
     * Бюджет проверяют после всех потерь и смены владельца через {@link Economy#review(Side)}.
     *
     * @param id номер выбывшего участника боя
     * @param battle клетка защитника, руин или любая клетка штурмуемого замка
     * @return позиция после выбытия воина
     * @throws IllegalArgumentException если воин отсутствует на карте
     * @throws IndexOutOfBoundsException если место боя за пределами карты
     */
    public WorldState removeCasualty(UnitId id, Cell battle) {
        deployment.requireLocation(id);
        Cell origin = StackSite.at(state.map(), battle).origin();
        return state.withSnapshot(state.snapshot().withoutUnit(id, state.map(), Optional.of(origin)));
    }

    WorldState removeUnit(UnitId id) {
        var cell = deployment.location(id);
        WorldState next = state.withSnapshot(state.snapshot().withoutUnit(id, state.map(), cell));
        if (cell.isPresent() && state.unit(id).orElseThrow().owner() instanceof Side side) {
            return next.economy().review(side);
        }
        return next;
    }

    private WorldState arrival(Deployment placed, MovementOrders next, Set<UnitId> members, Cell cell) {
        WorldState result = state.withTroops(placed, next);
        Optional<MapObject.Type> site = state.map().objectAt(cell).map(MapObject::type);
        if (site.isEmpty()) {
            return result;
        }
        if (site.orElseThrow() == MapObject.Type.LIBRARY) {
            return result.withSnapshot(result.snapshot().afterLibraryVisit(cell));
        }
        if (site.orElseThrow() == MapObject.Type.TEMPLE) {
            for (UnitId id : members) {
                result = result.withTempleVisited(id, cell);
            }
        }
        return result;
    }
}
