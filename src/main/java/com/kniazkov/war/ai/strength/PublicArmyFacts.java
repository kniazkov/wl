package com.kniazkov.war.ai.strength;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.StackMarker;
import java.util.List;

/** Открытые входы P07 чужой модели; география проверяется отдельно по идентичности карты. */
record PublicArmyFacts(List<Castle> castles, List<Stack> stacks, List<Cell> bags, List<Cell> guards) {
    static PublicArmyFacts capture(Inspection view) {
        return new PublicArmyFacts(view.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .sorted(Cell.ROW_ORDER).map(cell -> new Castle(cell, view.ownerAt(cell).orElseThrow())).toList(),
                view.stackMarkers().stream().sorted((a, b) -> Cell.ROW_ORDER.compare(a.origin(), b.origin()))
                        .map(marker -> new Stack(marker, types(view, marker))).toList(),
                view.bagCells().stream().sorted(Cell.ROW_ORDER).toList(),
                view.guardedRuinsCells().stream().sorted(Cell.ROW_ORDER).toList());
    }

    private static List<UnitType> types(Inspection view, StackMarker marker) {
        var cell = marker.origin();
        // Слоты своих бойцов проецируются ровно так же, как открытые значки для соперников.
        if (marker.owner() == view.observer()) {
            return view.ownStack(cell).orElseThrow().units().stream().map(Unit::type).toList();
        }
        return marker.garrison() ? view.castle(cell).orElseThrow().garrison()
                : view.stack(cell).orElseThrow().types();
    }

    private record Castle(Cell cell, Owner owner) {
    }

    private record Stack(StackMarker marker, List<UnitType> types) {
        private Stack {
            types = List.copyOf(types);
        }
    }
}
