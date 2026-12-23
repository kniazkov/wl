package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Состояние партии в одной позиции. Доступно ядру, у всех версий одна и та же карта.
 * Переход к следующей позиции сохраняет прежний снимок для независимых расчётов.
 */
public final class WorldState {
    private final WorldMap map;
    private final WorldSnapshot snapshot;

    /**
     * Создаёт позицию на карте без замков.
     *
     * @param map общая карта партии
     * @throws NullPointerException если карта не задана
     * @throws IllegalArgumentException если для замков карты нужны начальные данные
     */
    public WorldState(WorldMap map) {
        this(map, Map.of());
    }

    /**
     * Создаёт позицию до размещения начальных войск. Все руины ещё охраняются.
     *
     * @param map общая карта партии
     * @param castles начальные состояния по верхним левым клеткам всех замков
     * @throws IllegalArgumentException если замок пропущен или данные противоречат карте и правилам
     */
    public WorldState(WorldMap map, Map<Cell, CastleState> castles) {
        this(map, WorldSnapshot.initial(map, castles));
    }

    private WorldState(WorldMap map, WorldSnapshot snapshot) {
        this.map = Objects.requireNonNull(map, "map");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
    }

    /**
     * Восстанавливает позицию на карте той же партии, сохраняя следующий свободный номер.
     *
     * @param map карта партии
     * @param snapshot сохранённые данные позиции
     * @return восстановленная позиция
     * @throws NullPointerException если отсутствует карта или снимок
     * @throws IndexOutOfBoundsException если координаты объекта, стека или маршрута выходят за границы карты
     * @throws IllegalArgumentException если снимок противоречит карте, правилам или счётчику воинов
     */
    public static WorldState restore(WorldMap map, WorldSnapshot snapshot) {
        WorldState state = new WorldState(map, snapshot);
        snapshot.validate(map);
        return state;
    }

    /** {@return общедоступная география партии} */
    public WorldMap map() {
        return map;
    }

    /** {@return правила, закреплённые за партией при её создании} */
    public GameRules rules() {
        return snapshot.rules();
    }

    /** {@return неизменяемый снимок для сохранения вместе с картой партии} */
    public WorldSnapshot snapshot() {
        return snapshot;
    }

    /**
     * Выдаёт номер при размещении нового воина. Следующий номер меняется только в новой позиции.
     *
     * @return выданный номер и позиция для дальнейших действий
     * @throws ArithmeticException если следующий свободный номер не помещается в long
     */
    public UnitIdAllocation issueUnitId() {
        return issueUnitId(snapshot.units());
    }

    /**
     * Регистрирует воина и выдаёт ему номер одним переходом после проверки места размещения.
     *
     * @param type тип из каталога партии
     * @param owner владелец воина, для нейтрального защитника {@link Owner#NEUTRAL}
     * @return номер нового воина и позиция, в которой его можно найти
     * @throws IllegalArgumentException если тип принадлежит другой версии правил
     * @throws ArithmeticException если следующий свободный номер не помещается в long
     */
    public UnitIdAllocation addUnit(UnitType type, Owner owner) {
        snapshot.validateType(type);
        return issueUnitId(snapshot.units().add(snapshot.nextUnitId(), type, owner));
    }

    private UnitIdAllocation issueUnitId(UnitRegistry units) {
        return new UnitIdAllocation(snapshot.nextUnitId(), new WorldState(map, snapshot.afterIssue(units)));
    }

    /**
     * Находит воина по номеру в этой позиции. В другой позиции поиск выполняется заново.
     *
     * @param id постоянный номер воина
     * @return состояние воина или пустой результат, если его нет в позиции
     */
    public Optional<Unit> unit(UnitId id) {
        return snapshot.units().find(id);
    }

    /**
     * Записывает рассчитанный остаток очков движения одного воина.
     *
     * @param id номер воина
     * @param points остаток очков движения
     * @return позиция с обновлённым остатком
     * @throws IllegalArgumentException если воина нет в позиции или остаток недопустим
     */
    public WorldState withRemainingMovement(UnitId id, int points) {
        UnitRegistry updated = snapshot.units().update(id, unit -> unit.withRemainingMovement(points));
        return withUnits(updated, snapshot.deployment(), snapshot.orders());
    }

    /**
     * Учитывает посещение храма одним воином независимо от способа появления на клетке.
     *
     * @param id номер воина
     * @param cell клетка храма
     * @return позиция после благословения
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если воина нет в позиции или на клетке нет храма
     */
    public WorldState withTempleVisited(UnitId id, Cell cell) {
        Cell temple = WorldSnapshot.objectId(map, cell, MapObject.Type.TEMPLE);
        UnitRegistry updated = snapshot.units().update(id, unit -> unit.withTempleVisited(temple));
        return reordered(id, updated);
    }

    /**
     * Записывает состав бонусов одного рыцаря после операции с его вещами.
     *
     * @param id номер рыцаря
     * @param bonuses полный список его бонусов
     * @return позиция с обновлённым списком
     * @throws IllegalArgumentException если воина нет в позиции или бонусы назначены обычному воину
     */
    public WorldState withBonuses(UnitId id, List<Bonus> bonuses) {
        UnitRegistry updated = snapshot.units().update(id, unit -> unit.withBonuses(bonuses));
        return reordered(id, updated);
    }

    /**
     * Убирает выбывшего воина из реестра, стека и задания. Его номер остаётся занятым.
     *
     * @param id номер выбывшего воина
     * @return позиция без этого воина
     * @throws IllegalArgumentException если воина нет в позиции
     */
    public WorldState removeUnit(UnitId id) {
        return withUnits(snapshot.units().without(id), snapshot.deployment().remove(id),
                snapshot.orders().without(Set.of(id)));
    }

    /** {@return размещение воинов и операции с заданиями для этой позиции} */
    public Troops troops() {
        return new Troops(this);
    }

    /** {@return состояние замков и операции с ними в этой позиции} */
    public Castles castles() {
        return new Castles(this);
    }

    /**
     * Записывает результат захвата после выбытия защитников.
     *
     * @param cell любая клетка замка
     * @param side сторона, которой принадлежит замок
     * @return позиция с новым владельцем всех четырёх клеток
     * @throws IllegalArgumentException если в указанном месте нет замка
     * @throws IllegalStateException если ещё присутствует гарнизон другого владельца
     */
    public WorldState withCastleOwner(Cell cell, Side side) {
        Cell origin = WorldSnapshot.objectId(map, cell, MapObject.Type.CASTLE);
        Deployment current = snapshot.deployment();
        return withTroops(current.withCastle(origin, current.castle(origin).capturedBy(side)), snapshot.orders());
    }

    WorldState withTroops(Deployment deployment, MovementOrders orders) {
        return withUnits(snapshot.units(), deployment, orders);
    }

    private WorldState reordered(UnitId id, UnitRegistry units) {
        if (snapshot.units() == units) {
            return this;
        }
        return withUnits(units, snapshot.deployment().reorder(id, units), snapshot.orders());
    }

    private WorldState withUnits(UnitRegistry units, Deployment deployment, MovementOrders orders) {
        if (snapshot.units() == units && snapshot.deployment() == deployment && snapshot.orders() == orders) {
            return this;
        }
        return new WorldState(map, new WorldSnapshot(rules(), snapshot.nextUnitId(), snapshot.takenRuins(),
                units, deployment, orders));
    }

    /**
     * Проверяет состояние руин независимо от того, какая сторона их взяла.
     *
     * @param cell клетка руин
     * @return истина, если защитник уже побеждён
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если на клетке нет руин
     */
    public boolean ruinsTaken(Cell cell) {
        return snapshot.takenRuins().contains(WorldSnapshot.objectId(map, cell, MapObject.Type.RUINS));
    }

    /**
     * Фиксирует победу над защитником. Исходная позиция сохраняется.
     *
     * @param cell клетка взятых руин
     * @return новая позиция после победы
     * @throws IndexOutOfBoundsException если клетка вне карты
     * @throws IllegalArgumentException если на клетке нет руин
     * @throws IllegalStateException если руины уже взяты
     */
    public WorldState withRuinsTaken(Cell cell) {
        Cell id = WorldSnapshot.objectId(map, cell, MapObject.Type.RUINS);
        return new WorldState(map, snapshot.withRuinsTaken(id));
    }
}
