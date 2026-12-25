package com.kniazkov.war.ai.graph;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.core.view.OwnStackView;
import com.kniazkov.war.core.view.OwnUnitView;
import com.kniazkov.war.core.view.StackInspectionView;
import com.kniazkov.war.core.view.StackMarker;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Связи собственных воинов со стеком и приказом, видимый состав противников и общие отметки. */
record ArmyFacts(Map<Cell, OwnStackView> own, Map<Cell, StackInspectionView> enemy,
                 Map<UnitId, OwnUnitView> warriors, List<OrderView> orders,
                 List<StackMarker> markers, List<Cell> ownCells, List<Cell> enemyCells) {
    ArmyFacts {
        own = Map.copyOf(own);
        enemy = Map.copyOf(enemy);
        warriors = Map.copyOf(warriors);
        orders = List.copyOf(orders);
        markers = List.copyOf(markers);
        ownCells = List.copyOf(ownCells);
        enemyCells = List.copyOf(enemyCells);
    }

    static ArmyFacts capture(Inspection view) {
        Map<Cell, OwnStackView> stacks = new HashMap<>();
        Map<UnitId, OwnUnitView> warriors = new HashMap<>();
        for (var cell : view.ownStackCells()) {
            var stack = view.ownStack(cell).orElseThrow();
            stacks.put(cell, stack);
            for (var unit : stack.units()) {
                warriors.put(unit.id(), view.ownUnit(unit.id()).orElseThrow());
            }
        }
        Map<Cell, StackInspectionView> enemy = new HashMap<>();
        for (var cell : view.enemyStackCells()) {
            enemy.put(cell, view.stack(cell).orElseThrow());
        }
        return new ArmyFacts(stacks, enemy, warriors, view.ownOrders(), view.stackMarkers(),
                view.ownStackCells(), view.enemyStackCells());
    }
}
