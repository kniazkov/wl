package com.kniazkov.war.ai.ferry;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Снимок одного узла P07: перемещается только наш выбранный отряд, прочие факты неизменны. */
record WalkBoard(FleetBoard board, Cell source, Cell current, List<Unit> members, Set<UnitId> ids)
        implements RouteBoard {
    @Override
    public WorldMap map() {
        return board.map();
    }

    @Override
    public UnitCatalog catalog() {
        return board.catalog();
    }

    @Override
    public boolean library(Side side) {
        return board.library(side);
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return board.bagPresent(cell);
    }

    @Override
    public boolean guarded(Cell cell) {
        return board.guarded(cell);
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return board.hostile(cell, side);
    }

    @Override
    public List<Unit> units(Cell cell) {
        var site = site(cell);
        var present = board.units(site);
        if (site.equals(source)) {
            present = present.stream().filter(unit -> !ids.contains(unit.id())).toList();
        }
        if (!site.equals(current)) {
            return present;
        }
        var result = new ArrayList<>(present);
        result.addAll(members);
        return List.copyOf(result);
    }
}
