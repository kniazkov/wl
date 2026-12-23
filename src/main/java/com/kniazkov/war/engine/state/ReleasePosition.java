package com.kniazkov.war.engine.state;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.WorldMap;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.view.ReleaseView;
import java.util.Optional;
import java.util.Set;

/** Представление для расчёта выпуска без доступа вызывающего к полному состоянию партии. */
final class ReleasePosition implements ReleaseView {
    private final WorldMap map;
    private final Deployment deployment;
    private final Set<Cell> takenRuins;

    ReleasePosition(WorldState state) {
        map = state.map();
        deployment = state.snapshot().deployment();
        takenRuins = state.snapshot().takenRuins();
    }

    @Override
    public WorldMap map() {
        return map;
    }

    @Override
    public Optional<Owner> ownerAt(Cell cell) {
        return deployment.ownerAt(StackSite.at(map, cell));
    }

    @Override
    public int countAt(Cell cell) {
        Cell id = StackSite.at(map, cell).origin();
        return deployment.at(id).map(stack -> stack.members().size()).orElse(0);
    }

    @Override
    public boolean ruinsTaken(Cell cell) {
        return takenRuins.contains(cell);
    }
}
