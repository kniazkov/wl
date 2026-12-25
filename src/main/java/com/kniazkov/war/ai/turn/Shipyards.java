package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.Coasts;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnCastleView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Заказы для изолированных владений. Резервирует жалование корабля до набора новых войск. */
final class Shipyards {
    private static final UnitType SHIP = UnitCatalog.V1.ship();
    private final Coasts coasts;
    private final Inspection view;
    private final List<OwnCastleView> towns;
    private final List<Cell> targets;
    private final Set<Integer> served = new HashSet<>();
    private final Set<Cell> building = new HashSet<>();
    private long available;
    private boolean shortfall;

    Shipyards(Coasts coasts, Inspection view) {
        this.coasts = coasts;
        this.view = view;
        towns = view.ownCastleCells().stream().map(cell -> view.ownCastle(cell).orElseThrow()).toList();
        targets = view.map().objects(MapObject.Type.CASTLE).stream().map(MapObject::origin)
                .filter(cell -> view.castle(cell).isPresent()).toList();
        available = view.gold() / SHIP.productionTime().orElseThrow();
        for (var town : towns) {
            available += town.tax();
        }
        for (var site : view.ownStackCells()) {
            for (var unit : view.ownStack(site).orElseThrow().units()) {
                available -= unit.type().salary();
                if (unit.type() == SHIP) {
                    served.add(coasts.sea(site));
                }
            }
        }
        reserve();
    }

    private void reserve() {
        var yards = new LinkedHashMap<Integer, OwnCastleView>();
        for (var town : towns) {
            var exits = view.map().shipExits(town.castle());
            if (!town.products().contains(SHIP) || exits.isEmpty()) {
                continue;
            }
            int sea = coasts.sea(exits.getFirst());
            if (!served.contains(sea) && needed(town.castle(), sea)) {
                yards.merge(sea, town, (first, next) -> progress(first) >= progress(next) ? first : next);
            }
        }
        for (var entry : yards.entrySet()) {
            var town = entry.getValue();
            if (progress(town) > 0 || available >= SHIP.salary()) {
                served.add(entry.getKey());
                building.add(town.castle());
                available -= SHIP.salary();
            } else {
                shortfall = true;
            }
        }
    }

    private int progress(OwnCastleView town) {
        return town.order().filter(order -> order.type() == SHIP).map(ProductionOrder::spentRounds).orElse(-1);
    }

    private boolean needed(Cell from, int sea) {
        return coasts.serves(sea, from) && targets.stream().anyMatch(cell ->
                !coasts.connected(from, cell) && coasts.serves(sea, cell));
    }

    Optional<Command> release() {
        if (shortfall && served.isEmpty() && view.gold() == 0) {
            return new FleetWages(view, coasts).reduce(SHIP.salary() - available);
        }
        return Optional.empty();
    }

    Set<Cell> ships() {
        return Set.copyOf(building);
    }

    Set<Cell> ports() {
        var ports = new HashSet<Cell>();
        for (var town : towns) {
            var cell = town.castle();
            if (served.stream().anyMatch(sea -> needed(cell, sea)) && !localEnemy(cell)) {
                ports.add(cell);
            }
        }
        return Set.copyOf(ports);
    }

    private boolean localEnemy(Cell cell) {
        return targets.stream().anyMatch(other -> coasts.connected(cell, other)
                && view.ownerAt(other).orElseThrow() instanceof Side);
    }
}
