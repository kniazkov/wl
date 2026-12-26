package com.kniazkov.war.ai.projection;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.List;

/** Адаптер общих правил; включает обе стороны, но только их модельные, а не скрытые характеристики. */
record PresumedRouteBoard(PresumedPosition position) implements RouteBoard {
    @Override
    public WorldMap map() {
        return position.map();
    }

    @Override
    public UnitCatalog catalog() {
        return UnitCatalog.V1;
    }

    @Override
    public boolean library(Side side) {
        // Неизвестную исходную историю не подменяем подтверждённым условным визитом.
        return position.sites().readers().contains(side);
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return position.sites().bags().contains(site(cell));
    }

    @Override
    public boolean guarded(Cell cell) {
        return position.sites().guarded().contains(site(cell));
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return position.ownerAt(cell).filter(owner -> owner != side).isPresent();
    }

    @Override
    public List<Unit> units(Cell cell) {
        return position.roster().stack(site(cell)).stream().map(PresumedFighter::model).toList();
    }
}
