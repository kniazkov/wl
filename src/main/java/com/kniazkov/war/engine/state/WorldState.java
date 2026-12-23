package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.rules.GameRules;
import com.kniazkov.war.core.setup.ruins.RuinsSpec;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.library.LibraryView;
import com.kniazkov.war.engine.state.castle.CastleState;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Состояние партии в одной позиции. Доступно ядру, у всех версий одна и та же карта.
 * Переход к следующей позиции сохраняет прежний снимок для независимых расчётов.
 * Обращение по клетке за пределами карты приводит к {@link IndexOutOfBoundsException}.
 */
public final class WorldState {
    private final WorldMap map;
    private final WorldSnapshot snapshot;
    private final Optional<LibraryView> library;

    /**
     * Создаёт позицию без замков и руин.
     * @param map карта партии
     * @throws IllegalArgumentException если на карте есть замки или руины
     */
    public WorldState(WorldMap map) {
        this(map, Map.of());
    }

    /**
     * Создаёт позицию с замками, без руин.
     * @param map карта партии
     * @param castles начальные состояния по верхним левым клеткам всех замков
     * @throws IllegalArgumentException если на карте есть руины или неверно заданы замки
     */
    public WorldState(WorldMap map, Map<Cell, CastleState> castles) {
        this(map, castles, Map.of());
    }

    /**
     * Создаёт позицию до размещения начальных войск. Все руины ещё охраняются.
     *
     * @param map общая карта партии
     * @param castles начальные состояния по верхним левым клеткам всех замков
     * @param ruins исходные записи для всех клеток руин
     * @throws IllegalArgumentException если данные неполны или противоречат карте и правилам
     */
    public WorldState(WorldMap map, Map<Cell, CastleState> castles, Map<Cell, RuinsSpec> ruins) {
        this(map, WorldSnapshot.initial(map, castles, ruins));
    }

    private WorldState(WorldMap map, WorldSnapshot snapshot) {
        this.map = Objects.requireNonNull(map, "map");
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot");
        library = snapshot.libraryAccess().isEmpty() ? Optional.empty() : Optional.of(new Library(map, snapshot));
    }

    /**
     * Восстанавливает позицию на карте той же партии, включая содержимое мешков.
     * @param map карта партии
     * @param snapshot сохранённые данные позиции
     * @return восстановленная позиция
     * @throws NullPointerException если отсутствует карта или снимок
     * @throws IndexOutOfBoundsException если координаты в снимке выходят за границы карты
     * @throws IllegalArgumentException если снимок противоречит карте, правилам или счётчику воинов
     */
    public static WorldState restore(WorldMap map, WorldSnapshot snapshot) {
        snapshot.validate(map);
        return new WorldState(map, snapshot);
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
     * {@return общий справочник позиции или пустой результат до первого посещения библиотеки рыцарем стороны}
     * @param side сторона наблюдателя
     */
    public Optional<LibraryView> library(Side side) {
        return snapshot.libraryAccess().contains(side) ? library : Optional.empty();
    }

    /**
     * Выдаёт номер при размещении нового воина. Следующий номер меняется только в новой позиции.
     * @return выданный номер и позиция для дальнейших действий
     * @throws ArithmeticException если следующий свободный номер не помещается в long
     */
    public UnitIdAllocation issueUnitId() {
        return issueUnitId(snapshot.units());
    }

    /**
     * Регистрирует воина и выдаёт ему номер одним переходом после проверки места размещения.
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
     * {@return воин в данной позиции или пустой результат, если воина нет}
     * @param id постоянный номер воина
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
        return withSnapshot(snapshot.withRemainingMovement(id, points));
    }

    /**
     * Учитывает посещение храма одним воином независимо от способа появления на клетке.
     *
     * @param id номер воина
     * @param cell клетка храма
     * @return позиция после благословения
     * @throws IllegalArgumentException если воина нет в позиции или на клетке нет храма
     */
    public WorldState withTempleVisited(UnitId id, Cell cell) {
        Cell temple = WorldSnapshot.objectId(map, cell, MapObject.Type.TEMPLE);
        return withSnapshot(snapshot.updateAndReorder(id, unit -> unit.withTempleVisited(temple)));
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
        return withSnapshot(snapshot.updateAndReorder(id, unit -> unit.withBonuses(bonuses)));
    }

    /**
     * Убирает воина вне боя. Вещи остаются на его месте, на воде без моста и в горах пропадают.
     * Для потерь в бою служит {@link Troops#removeCasualty(UnitId, Cell)}.
     * @param id номер выбывшего воина
     * @return позиция без этого воина
     * @throws IllegalArgumentException если воина нет в позиции
     */
    public WorldState removeUnit(UnitId id) {
        return withSnapshot(snapshot.withoutUnit(id, map, snapshot.deployment().location(id)));
    }

    /** {@return мешки и операции с вещами рыцарей в этой позиции} */
    public Bags bags() {
        return new Bags(this);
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
     * @param cell любая клетка замка
     * @param side сторона, которой принадлежит замок
     * @return позиция с новым владельцем всех четырёх клеток
     * @throws IllegalArgumentException если в указанном месте нет замка
     * @throws IllegalStateException если ещё присутствует гарнизон другого владельца
     */
    public WorldState withCastleOwner(Cell cell, Side side) {
        Cell origin = WorldSnapshot.objectId(map, cell, MapObject.Type.CASTLE);
        return withSnapshot(snapshot.withCastleOwner(origin, side));
    }

    WorldState withTroops(Deployment deployment, MovementOrders orders) {
        return withSnapshot(snapshot.withUnits(snapshot.units(), deployment, orders));
    }

    WorldState withSnapshot(WorldSnapshot next) {
        return snapshot == next ? this : new WorldState(map, next);
    }

    /** {@return исходные описания руин и отметки об их взятии для ядра} */
    public RuinsState ruins() {
        return snapshot.ruins();
    }

    /**
     * Проверяет состояние руин независимо от того, какая сторона их взяла.
     * @param cell клетка руин
     * @return истина, если защитник уже побеждён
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
     * @throws IllegalArgumentException если на клетке нет руин
     * @throws IllegalStateException если руины уже взяты
     */
    public WorldState withRuinsTaken(Cell cell) {
        return withSnapshot(snapshot.withRuinsTaken(WorldSnapshot.objectId(map, cell, MapObject.Type.RUINS)));
    }
}
