package com.kniazkov.war.engine.movement;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.engine.state.WorldState;
import com.kniazkov.war.rules.movement.RouteBoard;
import java.util.List;

/**
 * Сведения ядра для общих правил движения.
 * @param world мир до действия
 */
public record Board(WorldState world) implements RouteBoard {
    @Override
    public WorldMap map() {
        return world.map();
    }

    @Override
    public UnitCatalog catalog() {
        return world.rules().units();
    }

    @Override
    public boolean library(Side side) {
        return world.snapshot().libraryAccess().contains(side);
    }

    @Override
    public boolean bagPresent(Cell cell) {
        return world.bags().at(cell).isPresent();
    }

    @Override
    public boolean guarded(Cell cell) {
        return world.ruins().specs().containsKey(cell) && !world.ruins().taken().contains(cell);
    }

    @Override
    public boolean hostile(Cell cell, Side side) {
        return world.troops().ownerAt(cell).filter(owner -> owner != side).isPresent();
    }

    @Override
    public int occupied(Cell cell) {
        return world.troops().stackAt(cell).map(stack -> stack.members().size()).orElse(0);
    }

    @Override
    public List<Unit> units(Cell cell) {
        return world.troops().stackAt(cell).stream().flatMap(stack -> stack.members().stream())
                .map(id -> world.unit(id).orElseThrow()).toList();
    }
}
