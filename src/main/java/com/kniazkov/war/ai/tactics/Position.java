package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.DistanceAtlas;
import com.kniazkov.war.ai.distance.TacticalRoutes;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnCastleView;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Один снимок доступных наблюдателю сил. Содержимое чужих стеков ограничено типами. */
final class Position {
    final Inspection view;
    final TacticalRoutes routes;
    private final Map<Cell, Objective> targets;
    private final Map<Cell, OwnCastleView> towns;
    private final Map<Cell, List<Unit>> troops;

    Position(DistanceAtlas atlas, Inspection view) {
        this.view = view;
        routes = atlas.routes(view);
        var cities = new LinkedHashMap<Cell, OwnCastleView>();
        var objects = new LinkedHashMap<Cell, Objective>();
        for (var castle : view.map().objects(MapObject.Type.CASTLE)) {
            var site = castle.origin();
            view.ownCastle(site).ifPresent(town -> cities.put(site, town));
            view.castle(site).ifPresent(town -> objects.put(site, Objective.castle(town)));
        }
        for (var cell : view.enemyStackCells()) {
            view.stack(cell).ifPresent(stack -> objects.put(cell, Objective.field(stack)));
        }
        var army = new LinkedHashMap<Cell, List<Unit>>();
        for (var cell : view.ownStackCells()) {
            army.put(cell, view.ownStack(cell).orElseThrow().units());
        }
        towns = Map.copyOf(cities);
        targets = Map.copyOf(objects);
        troops = Map.copyOf(army);
    }

    List<Unit> troops(Cell cell) {
        return troops.getOrDefault(cell, List.of());
    }

    OwnCastleView town(Cell cell) {
        return towns.get(cell);
    }

    Objective target(Cell cell) {
        return targets.get(cell);
    }

    List<Objective> castles() {
        return view.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .filter(targets::containsKey).map(targets::get).toList();
    }

    List<Objective> opponents() {
        return targets.values().stream().filter(target -> target.owner() instanceof Side)
                .sorted((a, b) -> compare(a.cell(), b.cell())).toList();
    }

    static int compare(Cell a, Cell b) {
        int row = Integer.compare(a.y(), b.y());
        return row != 0 ? row : Integer.compare(a.x(), b.x());
    }
}
