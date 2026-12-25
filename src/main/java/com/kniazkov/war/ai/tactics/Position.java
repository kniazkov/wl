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
    final Campaign campaign;
    final TacticalRoutes routes;
    private final Map<Cell, Objective> targets;
    private final Map<Cell, Integer> walls = new LinkedHashMap<>();
    private final Map<Cell, OwnCastleView> towns;
    private final Map<Cell, List<Unit>> troops;
    final boolean mobilizing;

    Position(DistanceAtlas atlas, Inspection view) {
        this(atlas, view, Campaign.EMPTY);
    }

    Position(DistanceAtlas atlas, Inspection view, Campaign campaign) {
        this.campaign = campaign;
        this.view = view;
        routes = atlas.routes(view);
        var cities = new LinkedHashMap<Cell, OwnCastleView>();
        var objects = new LinkedHashMap<Cell, Objective>();
        for (var castle : view.map().objects(MapObject.Type.CASTLE)) {
            var site = castle.origin();
            view.ownCastle(site).ifPresent(town -> cities.put(site, town));
            view.castle(site).ifPresent(town -> {
                objects.put(site, Objective.castle(town));
                walls.put(site, town.fortification());
            });
        }
        var army = new LinkedHashMap<Cell, List<Unit>>();
        for (var cell : view.ownStackCells()) {
            army.put(cell, view.ownStack(cell).orElseThrow().units());
        }
        towns = Map.copyOf(cities);
        troops = Map.copyOf(army);
        mobilizing = towns.size() > 1 && objects.values().stream()
                .anyMatch(city -> city.owner() instanceof Side && campaign.overdue(city.cell()));
        evaluateSiege(objects, campaign);
        for (var cell : view.enemyStackCells()) {
            view.stack(cell).ifPresent(stack -> objects.put(cell, Objective.field(stack)));
        }
        targets = Map.copyOf(objects);
    }

    private void evaluateSiege(Map<Cell, Objective> castles, Campaign campaign) {
        castles.replaceAll((site, target) -> {
            if (campaign.stalled(site) && target.units().stream().anyMatch(type -> type.canCarryBonuses())) {
                int fort = walls.get(site) + campaign.caution(site);
                walls.put(site, fort);
                return target.reinforced(fort);
            }
            return target;
        });
        var enemies = castles.values().stream().filter(city -> city.owner() instanceof Side).toList();
        if (enemies.size() == 1) {
            var last = enemies.getFirst();
            if (campaign.stalled(last.cell())) {
                castles.put(last.cell(), last.decisive(victory()));
            }
        }
    }

    boolean opposingCastle(Cell cell) {
        return walls.containsKey(cell) && targets.get(cell).owner() instanceof Side;
    }

    int walls(Cell site) {
        return walls.get(site);
    }

    double victory() {
        double army = troops.values().stream().flatMap(List::stream)
                .mapToDouble(unit -> unit.strength() + unit.bonusValue()
                        + (unit.type().canCarryBonuses() ? 2 : 0)).sum();
        double holdings = towns.values().stream().mapToDouble(Objective::holding).sum();
        return 2 * Math.max(50, army + holdings);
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
