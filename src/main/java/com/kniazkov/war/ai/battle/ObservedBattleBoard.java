package com.kniazkov.war.ai.battle;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.RuinsInspectionView;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.List;

/** Проекция открытых сведений одной стороны для общих правил P10. */
record ObservedBattleBoard(Inspection facts, ObservedRoster roster) implements RouteBoard {
    @Override
    public WorldMap map() {
        return facts.map();
    }

    @Override
    public UnitCatalog catalog() {
        return UnitCatalog.V1;
    }

    @Override
    public boolean library(Side side) {
        return side == facts.observer() && facts.library().isPresent();
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return facts.bag(cell) != BagInspectionView.ABSENT;
    }

    @Override
    public boolean guarded(Cell cell) {
        return facts.ruins(cell).filter(ruins -> ruins != RuinsInspectionView.TAKEN).isPresent();
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return castle(cell) ? facts.ownerAt(cell).filter(owner -> owner != side).isPresent()
                : units(cell).stream().findFirst().filter(unit -> unit.owner() != side).isPresent();
    }

    @Override
    public List<Unit> units(Cell cell) {
        return roster.units(site(cell));
    }
}
