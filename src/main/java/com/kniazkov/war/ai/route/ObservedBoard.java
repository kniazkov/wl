package com.kniazkov.war.ai.route;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.List;

/** Адаптер общих правил к доступным наблюдателю сведениям. Чужих характеристик не запрашивает. */
record ObservedBoard(Inspection view) implements RouteBoard {
    @Override
    public WorldMap map() {
        return view.map();
    }

    @Override
    public UnitCatalog catalog() {
        return UnitCatalog.V1;
    }

    @Override
    public boolean library(Side side) {
        return side == view.observer() && view.library().isPresent();
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return view.bag(cell) != BagInspectionView.ABSENT;
    }

    @Override
    public boolean guarded(Cell cell) {
        return view.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent();
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return view.ownerAt(cell).filter(owner -> owner != side).isPresent();
    }

    @Override
    public List<Unit> units(Cell cell) {
        return view.ownStack(cell).map(OwnStackView::units).orElse(List.of());
    }
}
