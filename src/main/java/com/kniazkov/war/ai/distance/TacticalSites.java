package com.kniazkov.war.ai.distance;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.view.Inspection;
import java.util.List;
import java.util.Set;

/** Доступные наблюдателю цели и занятые клетки для всех поисков одной позиции. */
final class TacticalSites {
    private final Side observer;
    private final Set<Cell> bags;
    private final Site[] sites;
    private final boolean[] guarded;
    private final Cell[] visits;

    TacticalSites(MovementGraph graph, Inspection view) {
        observer = view.observer();
        bags = Set.copyOf(view.bagCells());
        sites = new Site[graph.area()];
        guarded = new boolean[graph.area()];
        visits = new Cell[graph.area()];
        for (var type : List.of(MapObject.Type.TEMPLE, MapObject.Type.LIBRARY)) {
            for (var object : view.map().objects(type)) {
                visits[graph.vertex(object.origin())] = object.origin();
            }
        }
        for (var castle : view.map().objects(MapObject.Type.CASTLE)) {
            var cell = castle.origin();
            sites[graph.vertex(cell)] = new Site(cell, view.ownerAt(cell).orElseThrow(), UnitStack.CASTLE_LIMIT, true);
        }
        for (var marker : view.stackMarkers()) {
            var cell = marker.origin();
            int capacity = marker.garrison() ? UnitStack.CASTLE_LIMIT : UnitStack.FIELD_LIMIT;
            sites[graph.vertex(cell)] = new Site(cell, marker.owner(), capacity - marker.size(), marker.garrison());
        }
        for (var cell : bags) {
            int vertex = graph.vertex(cell);
            if (sites[vertex] == null) {
                visits[vertex] = cell;
            }
        }
        view.guardedRuinsCells().forEach(cell -> guarded[graph.vertex(cell)] = true);
    }

    Site at(int vertex) {
        return sites[vertex];
    }

    boolean guarded(int vertex) {
        return guarded[vertex];
    }

    Cell visit(int vertex) {
        return visits[vertex];
    }

    boolean exposed(int vertex, Side side) {
        return side != observer && visits[vertex] != null && sites[vertex] == null && bags.contains(visits[vertex]);
    }

    record Site(Cell cell, Owner owner, int free, boolean castle) {
    }
}
