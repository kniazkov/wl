package com.kniazkov.war.ai.graph;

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

/** Индекс фактов P01. Реализует осмотр только по сохранённым вершинам и связям, без обращения к ядру. */
record PositionFacts(Side observer, long gold, WorldMap map, CastleFacts castles, ArmyFacts army, SiteFacts sites)
        implements Inspection {
    static PositionFacts capture(Inspection view) {
        // География неизменяема, сведения о состоянии берём только из разрешённых запросов Inspection.
        return new PositionFacts(view.observer(), view.gold(), view.map(),
                CastleFacts.capture(view), ArmyFacts.capture(view), SiteFacts.capture(view));
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        Cell origin = origin(cell);
        if (castles.own().containsKey(origin)) {
            return Optional.of(observer);
        }
        if (castles.other().containsKey(origin)) {
            return Optional.of(castles.other().get(origin).owner());
        }
        if (army.own().containsKey(origin)) {
            return Optional.of(observer);
        }
        return Optional.ofNullable(army.enemy().get(origin)).map(StackInspectionView::owner);
    }

    @Override
    public List<StackMarker> stackMarkers() {
        return army.markers();
    }

    @Override
    public Optional<Cell> startingCastle() {
        return castles.starting();
    }

    @Override
    public List<Cell> ownCastleCells() {
        return castles.ownCells();
    }

    @Override
    public Optional<OwnCastleView> ownCastle(Cell cell) {
        return Optional.ofNullable(castles.own().get(origin(cell)));
    }

    @Override
    public List<Cell> ownStackCells() {
        return army.ownCells();
    }

    @Override
    public Optional<OwnStackView> ownStack(Cell cell) {
        return Optional.ofNullable(army.own().get(origin(cell)));
    }

    @Override
    public Optional<OwnUnitView> ownUnit(UnitId id) {
        return Optional.ofNullable(army.warriors().get(id));
    }

    @Override
    public List<OrderView> ownOrders() {
        return army.orders();
    }

    @Override
    public List<Cell> enemyStackCells() {
        return army.enemyCells();
    }

    @Override
    public Optional<StackInspectionView> stack(Cell cell) {
        return Optional.ofNullable(army.enemy().get(origin(cell)));
    }

    @Override
    public Optional<CastleInspectionView> castle(Cell cell) {
        return Optional.ofNullable(castles.other().get(origin(cell)));
    }

    @Override
    public List<Cell> bagCells() {
        return sites.bagCells();
    }

    @Override
    public BagInspectionView bag(Cell cell) {
        return sites.bags().getOrDefault(origin(cell), BagInspectionView.ABSENT);
    }

    @Override
    public Optional<LibraryView> library() {
        return sites.library();
    }

    @Override
    public List<Cell> guardedRuinsCells() {
        return sites.guardedRuins();
    }

    @Override
    public Optional<RuinsInspectionView> ruins(Cell cell) {
        return Optional.ofNullable(sites.ruins().get(origin(cell)));
    }

    private Cell origin(Cell cell) {
        return map.objectAt(cell).filter(object -> object.type() == MapObject.Type.CASTLE)
                .map(MapObject::origin).orElse(cell);
    }
}
