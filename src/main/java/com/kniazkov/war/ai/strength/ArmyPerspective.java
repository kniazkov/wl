package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.CastleInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.OwnUnitView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.core.view.StackInspectionView;
import com.kniazkov.war.core.view.StackMarker;
import com.kniazkov.war.core.view.library.LibraryView;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Временная перспектива для расчёта маршрутов по известным войскам. Никогда не получает
 * осмотр от лица чужой стороны: её состав восстанавливается по видимым значкам P01.
 * Внутренние номера и обычный запас чужих воинов — модель маршрута, а не факты партии;
 * наружу передаём только ссылки reference, а не вымышленные идентификаторы.
 */
public final class ArmyPerspective implements Inspection {
    private final Inspection facts;
    private final Side side;
    private final VisibleWarriors army;

    /**
     * Создаёт модель для стороны без доступа к её скрытым сведениям.
     * @param facts исходный осмотр одного наблюдателя
     * @param side владелец моделируемых войск
     */
    public ArmyPerspective(Inspection facts, Side side) {
        this.facts = facts;
        this.side = side;
        army = new VisibleWarriors(facts, side);
    }

    /**
     * Переводит локальный номер модели в доступную наблюдателю ссылку.
     * @param model номер в этой проекции
     * @return постоянный свой номер или видимый чужой значок
     */
    public FighterRef reference(UnitId model) {
        return army.reference(model);
    }

    @Override
    public Side observer() {
        return side;
    }

    @Override
    public long gold() {
        if (original()) {
            return facts.gold();
        }
        throw new UnsupportedOperationException("Чужая казна не известна в этой перспективе");
    }

    @Override
    public WorldMap map() {
        return facts.map();
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        return facts.ownerAt(cell);
    }

    @Override
    public List<StackMarker> stackMarkers() {
        return facts.stackMarkers();
    }

    @Override
    public Optional<Cell> startingCastle() {
        if (original()) {
            return facts.startingCastle();
        }
        throw new UnsupportedOperationException("История владения чужими замками не известна");
    }

    @Override
    public List<Cell> ownCastleCells() {
        return map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .filter(cell -> ownerAt(cell).filter(owner -> owner == side).isPresent())
                .sorted(Cell.ROW_ORDER).toList();
    }

    @Override
    public Optional<OwnCastleView> ownCastle(Cell cell) {
        if (original()) {
            return facts.ownCastle(cell);
        }
        throw new UnsupportedOperationException("Заказы и личные сведения чужих замков не известны");
    }

    @Override
    public List<Cell> ownStackCells() {
        return army.cells();
    }

    @Override
    public Optional<OwnStackView> ownStack(Cell cell) {
        return army.stack(site(cell));
    }

    @Override
    public Optional<OwnUnitView> ownUnit(UnitId id) {
        return army.unit(id);
    }

    @Override
    public List<OrderView> ownOrders() {
        // P08 оценивает полный потенциальный ход, а не обязательства конкретной операции P29/P30.
        return List.of();
    }

    @Override
    public List<Cell> enemyStackCells() {
        return facts.stackMarkers().stream().filter(marker -> !marker.garrison() && marker.owner() != side)
                .map(StackMarker::origin).sorted(Cell.ROW_ORDER).toList();
    }

    @Override
    public Optional<StackInspectionView> stack(Cell cell) {
        if (isCastle(cell)) {
            return Optional.empty();
        }
        return facts.stack(cell).filter(stack -> stack.owner() != side).or(() -> publicOwnStack(cell));
    }

    private Optional<StackInspectionView> publicOwnStack(Cell cell) {
        return facts.ownStack(cell).filter(stack -> !original()).map(stack -> new StackInspectionView(
                stack.cell(), facts.observer(), stack.units().stream().map(unit -> unit.type()).toList()));
    }

    @Override
    public Optional<CastleInspectionView> castle(Cell cell) {
        if (!isCastle(cell) || ownerAt(cell).filter(owner -> owner == side).isPresent()) {
            return Optional.empty();
        }
        return facts.castle(cell).map(this::publicCastle).or(() -> publicOwnCastle(cell));
    }

    private CastleInspectionView publicCastle(CastleInspectionView castle) {
        return new CastleInspectionView(castle.castle(), castle.owner(), castle.fortification(), castle.garrison(),
                castle.products(), OptionalInt.empty(), Optional.empty());
    }

    private Optional<CastleInspectionView> publicOwnCastle(Cell cell) {
        return facts.ownCastle(cell).map(castle -> new CastleInspectionView(castle.castle(), facts.observer(),
                castle.fortification(), facts.ownStack(cell).stream().flatMap(stack -> stack.units().stream())
                .map(unit -> unit.type()).toList(), castle.products(), OptionalInt.empty(), Optional.empty()));
    }

    @Override
    public List<Cell> bagCells() {
        return facts.bagCells();
    }

    @Override
    public BagInspectionView bag(Cell cell) {
        var visible = facts.bag(cell);
        return original() || visible == BagInspectionView.ABSENT ? visible : BagInspectionView.HIDDEN;
    }

    @Override
    public Optional<LibraryView> library() {
        return original() ? facts.library() : Optional.empty();
    }

    @Override
    public List<Cell> guardedRuinsCells() {
        return facts.guardedRuinsCells();
    }

    @Override
    public Optional<RuinsInspectionView> ruins(Cell cell) {
        return original() ? facts.ruins(cell) : facts.ruins(cell).map(view ->
                view == RuinsInspectionView.TAKEN ? view : RuinsInspectionView.UNKNOWN);
    }

    private boolean original() {
        return side == facts.observer();
    }

    private boolean isCastle(Cell cell) {
        return map().objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE).isPresent();
    }

    private Cell site(Cell cell) {
        return map().objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(MapObject::origin).orElse(cell);
    }
}
