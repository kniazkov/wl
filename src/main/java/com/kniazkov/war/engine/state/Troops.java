package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.rules.sites.SiteArrival;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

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
     * Находит только полевой стек, в том числе на воде, мосту и в зданиях вне замков.
     * @param cell клетка карты
     * @return стек на клетке или пустой результат для любой клетки замка и свободного места
     * @throws IndexOutOfBoundsException если клетка вне карты
     */
    public Optional<UnitStack> fieldStackAt(Cell cell) {
        return StackSite.at(state.map(), cell).castle() ? Optional.empty() : deployment.at(cell);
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
        return stackAt(cell).map(orders::forStack).orElse(List.of());
    }

    /**
     * Регистрирует и размещает нового воина. При отказе номер остаётся свободным.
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
     * @param side сторона, отменяющая задание
     * @param members выбранные воины одного своего стека
     * @return позиция после отмены
     * @throws IllegalArgumentException если выбраны чужие воины, больше восьми, никто или разные стеки
     */
    public WorldState cancel(Side side, Set<UnitId> members) {
        return tryCancel(side, members)
                .orElseThrow(() -> new IllegalArgumentException("Для отмены нужны воины одного своего стека"));
    }

    /**
     * Проверяет весь выбор до отмены. Если заданий не было, сохраняет исходный экземпляр позиции.
     * @param side сторона, отменяющая задание
     * @param members номера выделенных воинов
     * @return позиция после отмены или пустой результат при недопустимом выборе
     */
    public Optional<WorldState> tryCancel(Side side, Set<UnitId> members) {
        Set<UnitId> selected = Set.copyOf(members);
        return deployment.selectedLocation(side, selected)
                .map(origin -> state.withTroops(deployment, orders.without(selected)));
    }

    /**
     * Записывает один уже разрешённый шаг всей группы. По прибытии на последнюю клетку
     * обычного маршрута снимает задание. Очки движения учитываются отдельно.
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

    /**
     * Убирает всю армию стороны, уже лишившейся замков. Вещи остаются на местах стеков с опорой.
     * @param side выбывшая сторона
     * @return мир без её воинов, стеков и приказов
     * @throws IllegalStateException если у стороны остался замок
     */
    public WorldState disband(Side side) {
        if (deployment.castleOwners().contains(side)) {
            throw new IllegalStateException("У стороны ещё есть замок " + side);
        }
        var snapshot = state.snapshot();
        var units = snapshot.units();
        var ids = units.ids(side);
        if (ids.isEmpty()) {
            return state;
        }
        var sites = Set.copyOf(deployment.stacksOf(side));
        var updated = snapshot.withUnits(units.without(side, ids), deployment.without(side, ids, sites),
                orders.without(side, ids));
        return state.withSnapshot(updated.withBags(BagPlacement.afterElimination(state, sites)));
    }

    /**
     * Завершает атаку после передачи города. Корабли остаются у берега, остальные победители входят в город.
     * @param side победитель
     * @param castle клетка уже занятого замка
     * @param survivors уцелевшие участники атаки из одного соседнего стека, включая корабли
     * @return мир с завершёнными приказами участников атаки
     * @throws IllegalArgumentException если город, исходное место или состав не подходят
     */
    public WorldState occupy(Side side, Cell castle, Set<UnitId> survivors) {
        var members = Set.copyOf(survivors);
        var from = StackSite.at(state.map(), deployment.commonLocation(side, members));
        var target = StackSite.at(state.map(), castle);
        if (!target.castle() || !from.adjacentTo(target) || deployment.castle(target.origin()).owner() != side) {
            throw new IllegalArgumentException("Нужен соседний захваченный замок " + castle);
        }
        var landing = members.stream().filter(id -> state.snapshot().units().require(id).type().canJoinGarrison())
                .collect(Collectors.toUnmodifiableSet());
        var placed = landing.isEmpty() ? deployment : deployment.move(side, landing, target, state.snapshot());
        return state.withTroops(placed, orders.without(members));
    }

    WorldState removeUnit(UnitId id) {
        var cell = deployment.location(id);
        WorldState next = state.withSnapshot(state.snapshot().withoutUnit(id, state.map(), cell));
        if (cell.isPresent() && state.unit(id).orElseThrow().owner() instanceof Side side) {
            return next.economy().review(side);
        }
        return next;
    }
    WorldState arrival(Deployment placed, MovementOrders next, Set<UnitId> members, Cell cell) {
        WorldState result = state.withTroops(placed, next);
        var effect = SiteArrival.at(state.map(), cell);
        if (effect.temple().isPresent()) {
            for (UnitId id : members) {
                result = result.withSnapshot(result.snapshot().updateAndReorder(id, effect::bless));
            }
        }
        if (effect.library()) {
            var readers = result.troops().stackAt(cell).stream().flatMap(stack -> stack.members().stream())
                    .map(id -> state.unit(id).orElseThrow()).toList();
            var current = result;
            return effect.reader(readers).map(side -> current.withSnapshot(current.snapshot().grantLibrary(side)))
                    .orElse(current);
        }
        return result;
    }
}
