package com.kniazkov.war.rules.combat;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.rules.movement.RouteBoard;
import com.kniazkov.war.rules.stack.StackOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Локальная расстановка одной ветви после боя; прочие открытые сведения не меняются. */
final class ContinuationBoard implements RouteBoard {
    private final RouteBoard original;
    private final Map<Cell, List<Unit>> changed = new HashMap<>();
    private final BattleScenario scenario;
    private boolean captured;

    ContinuationBoard(BattleScenario scenario) {
        original = scenario.board();
        this.scenario = scenario;
    }

    @Override
    public WorldMap map() {
        return original.map();
    }

    @Override
    public UnitCatalog catalog() {
        return original.catalog();
    }

    @Override
    public boolean library(Side side) {
        return original.library(side);
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return original.bagPresent(cell);
    }

    @Override
    public boolean guarded(Cell cell) {
        return original.guarded(cell);
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        var origin = site(cell);
        if (castle(origin)) {
            return captured && origin.equals(scenario.target().cell())
                    ? scenario.attacker() != side : original.hostile(origin, side);
        }
        return changed.containsKey(origin)
                ? !units(origin).isEmpty() && units(origin).getFirst().owner() != side
                : original.hostile(origin, side);
    }

    @Override
    public List<Unit> units(Cell cell) {
        var key = site(cell);
        return changed.getOrDefault(key, original.units(key));
    }

    void set(Cell cell, List<Unit> units) {
        changed.put(site(cell), units.stream().sorted(StackOrder.INSTANCE).toList());
    }

    void capture() {
        captured = true;
    }

    void arrive(Cell cell, List<Unit> arriving) {
        var units = new ArrayList<>(units(cell));
        boolean temple = map().objectAt(cell).filter(object -> object.type() == MapObject.Type.TEMPLE).isPresent();
        arriving.forEach(unit -> units.add(temple ? unit.withTempleVisited(site(cell)) : unit));
        set(cell, units);
    }

    Map<Cell, List<Unit>> positions() {
        return Map.copyOf(changed);
    }
}
