package com.kniazkov.war.ai.turn;

import com.kniazkov.war.ai.distance.Coasts;
import com.kniazkov.war.core.command.CastleCommand;
import com.kniazkov.war.core.command.Command;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.Inspection;
import com.kniazkov.war.core.view.OwnCastleView;
import java.util.ArrayList;
import java.util.Comparator;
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

    Optional<Command> next(Set<Cell> managed) {
        if (shortfall && served.isEmpty() && view.gold() == 0) {
            var saving = new FleetWages(view, coasts).reduce(SHIP.salary() - available);
            if (saving.isPresent()) {
                return saving;
            }
        }
        var ordered = new ArrayList<>(towns);
        ordered.sort(Comparator.comparing(town -> !building.contains(town.castle())));
        for (var town : ordered) {
            if (town.productionBlocked()) {
                continue;
            }
            var desired = choose(town);
            var active = town.order().map(ProductionOrder::type);
            if (managed.add(town.castle()) && !desired.equals(active)) {
                return Optional.of(new CastleCommand.Production(town.castle(), desired, true));
            }
        }
        return Optional.empty();
    }

    private Optional<UnitType> choose(OwnCastleView town) {
        var cell = town.castle();
        if (building.contains(cell)) {
            return Optional.of(SHIP);
        }
        boolean local = targets.stream().anyMatch(target -> coasts.connected(cell, target));
        boolean remote = !localEnemy(cell);
        boolean transport = served.stream().anyMatch(sea -> coasts.serves(sea, cell));
        if (remote && full(cell)) {
            return Optional.empty();
        }
        var active = town.order().filter(order -> order.type() != SHIP);
        var best = active.map(ProductionOrder::type).or(() -> town.products().stream()
                .filter(UnitType::canJoinGarrison)
                .filter(type -> local || transport || type.canFly())
                .max(Comparator.comparingInt(UnitType::strength)));
        if (best.isPresent()) {
            int wage = best.orElseThrow().salary();
            if (remote && wage > available && active.map(ProductionOrder::spentRounds).orElse(0) == 0) {
                return Optional.empty();
            }
            available -= wage;
        }
        return best;
    }

    private boolean localEnemy(Cell cell) {
        return targets.stream().anyMatch(other -> coasts.connected(cell, other)
                && view.ownerAt(other).orElseThrow() instanceof Side);
    }

    private boolean full(Cell cell) {
        return view.ownStack(cell).stream().flatMap(stack -> stack.units().stream())
                .map(Unit::type).filter(type -> !type.canFly()).count() >= UnitStack.FIELD_LIMIT;
    }
}
