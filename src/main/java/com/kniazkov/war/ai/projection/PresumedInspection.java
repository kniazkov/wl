package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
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

/** Узкий адаптер маршрутов P03–P07, не источник частных сведений отвечающей стороны. */
record PresumedInspection(PresumedPosition position, Side observer) implements Inspection {

    @Override
    public long gold() {
        throw unknown("казна");
    }

    @Override
    public WorldMap map() {
        return position.map();
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        return position.ownerAt(cell);
    }

    @Override
    public List<StackMarker> stackMarkers() {
        return cells().stream().map(cell -> {
            var group = position.roster().stack(cell);
            return new StackMarker(cell, group.getFirst().model().owner(), group.size(),
                    position.castles().containsKey(cell));
        }).toList();
    }

    @Override
    public Optional<Cell> startingCastle() {
        throw unknown("история владения городами");
    }

    @Override
    public List<Cell> ownCastleCells() {
        return position.castles().values().stream().filter(town -> town.owner() == observer())
                .map(PresumedCastle::cell).sorted(Cell.ROW_ORDER).toList();
    }

    @Override
    public Optional<OwnCastleView> ownCastle(Cell cell) {
        if (position.castles().containsKey(position.site(cell)) && owned(cell)) {
            // Тип OwnCastleView требует настоящие налог, заказ и дату покупки. Их не подставляем.
            throw unknown("частное состояние замка");
        }
        return Optional.empty();
    }

    @Override
    public List<Cell> ownStackCells() {
        return cells().stream().filter(this::owned).toList();
    }

    @Override
    public Optional<OwnStackView> ownStack(Cell cell) {
        var origin = position.site(cell);
        var units = units(origin);
        return units.isEmpty() || !owned(origin) ? Optional.empty()
                : Optional.of(new OwnStackView(origin, units, List.of()));
    }

    @Override
    public Optional<OwnUnitView> ownUnit(UnitId id) {
        return position.roster().fighter(id).filter(fighter -> fighter.model().owner() == observer())
                .map(fighter -> new OwnUnitView(routeUnit(fighter), fighter.cell(), Optional.empty()));
    }

    @Override
    public List<OrderView> ownOrders() {
        // Для маршрута учитываем отсутствие ИЗВЕСТНЫХ назначений. Это не факт отмены всех приказов.
        return List.of();
    }

    @Override
    public List<Cell> enemyStackCells() {
        return cells().stream().filter(cell -> !owned(cell) && !position.castles().containsKey(cell)).toList();
    }

    @Override
    public Optional<StackInspectionView> stack(Cell cell) {
        var origin = position.site(cell);
        var units = units(origin);
        if (position.castles().containsKey(origin) || units.isEmpty() || owned(origin)) {
            return Optional.empty();
        }
        return Optional.of(new StackInspectionView(origin, (Side) units.getFirst().owner(),
                units.stream().map(Unit::type).toList()));
    }

    @Override
    public Optional<CastleInspectionView> castle(Cell cell) {
        var origin = position.site(cell);
        var town = position.castles().get(origin);
        if (town == null || owned(origin)) {
            return Optional.empty();
        }
        return Optional.of(new CastleInspectionView(origin, town.owner(), town.walls(),
                units(origin).stream().map(Unit::type).toList(), town.products(),
                observer == position.actor() ? town.tax()
                        : OptionalInt.empty(), Optional.empty()));
    }

    @Override
    public List<Cell> bagCells() {
        return position.sites().bags().stream().sorted(Cell.ROW_ORDER).toList();
    }

    @Override
    public BagInspectionView bag(Cell cell) {
        return position.sites().bags().contains(position.site(cell)) ? BagInspectionView.HIDDEN
                : BagInspectionView.ABSENT;
    }

    @Override
    public Optional<LibraryView> library() {
        // Даже после условного посещения содержимое не появляется из закрытого мира.
        return Optional.empty();
    }

    @Override
    public boolean libraryAccess() {
        return position.sites().readers().contains(observer);
    }

    @Override
    public List<Cell> guardedRuinsCells() {
        return position.sites().guarded().stream().sorted(Cell.ROW_ORDER).toList();
    }

    @Override
    public Optional<RuinsInspectionView> ruins(Cell cell) {
        var origin = position.site(cell);
        return map().objectAt(origin).filter(object -> object.type() == MapObject.Type.RUINS)
                .map(object -> position.sites().guarded().contains(origin)
                        ? RuinsInspectionView.UNKNOWN : RuinsInspectionView.TAKEN);
    }

    private List<Cell> cells() {
        return position.roster().stacks().keySet().stream().sorted(Cell.ROW_ORDER).toList();
    }

    private List<Unit> units(Cell cell) {
        return position.roster().stack(position.site(cell)).stream().map(this::routeUnit).toList();
    }

    private Unit routeUnit(PresumedFighter fighter) {
        var unit = fighter.model();
        // Для иного цвета известны лишь тип и место в условной расстановке.
        // Даже известный исходному наблюдателю личный бонус не переносится сюда.
        return observer == position.actor() ? unit : new Unit(unit.id(), unit.type(), unit.owner());
    }

    private boolean owned(Cell cell) {
        return ownerAt(cell).filter(owner -> owner == observer()).isPresent();
    }

    private static UnsupportedOperationException unknown(String field) {
        return new UnsupportedOperationException("Неизвестно частное свойство: " + field);
    }
}
