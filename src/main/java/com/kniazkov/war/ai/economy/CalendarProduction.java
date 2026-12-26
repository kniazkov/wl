package com.kniazkov.war.ai.economy;

import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.economy.Budget;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.production.PlannedRelease;
import com.kniazkov.war.core.production.ProductionOrder;
import com.kniazkov.war.core.production.ReleaseRequest;
import com.kniazkov.war.rules.production.ReleasePlanner;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Один переход производства теми же ProductionOrder и ReleasePlanner, что использует ядро. */
final class CalendarProduction {
    private final CalendarWorld world;

    CalendarProduction(CalendarWorld world) {
        this.world = world;
    }

    Budget preview() {
        var budget = world.current();
        long extra = prepare().releases().stream().filter(release -> !release.blocked())
                .mapToLong(release -> release.request().type().salary()).sum();
        return new Budget(budget.taxes(), budget.salaries() + extra);
    }

    List<PlannedRelease> advance(int round) {
        var prepared = prepare();
        world.towns.putAll(prepared.advanced());
        for (var release : prepared.releases()) {
            var request = release.request();
            var town = world.ownTown(request.castle());
            var next = release.blocked() ? Optional.<ProductionOrder>empty()
                    : Optional.of(new ProductionOrder(request.type()));
            world.towns.put(town.cell(), town.withOrder(next));
            release.destination().ifPresent(cell -> world.forces.add(
                    new FighterId.Release(round, town.cell()), request.type(), world.side, cell));
        }
        return prepared.releases();
    }

    private Prepared prepare() {
        var advanced = new LinkedHashMap<Cell, CalendarTown>();
        var requests = new ArrayList<ReleaseRequest>();
        for (var town : world.owned()) {
            town.order().ifPresent(order -> {
                var next = order.advance(bonuses(town.cell()));
                advanced.put(town.cell(), town.withOrder(Optional.of(next)));
                if (next.ready()) {
                    requests.add(new ReleaseRequest(world.side, town.cell(), next.type()));
                }
            });
        }
        return new Prepared(Map.copyOf(advanced), ReleasePlanner.INSTANCE.plan(world, requests));
    }

    private int bonuses(Cell cell) {
        return Math.toIntExact(world.forces.at(cell).stream()
                .flatMap(unit -> unit.bonuses().stream().flatMap(List::stream))
                .filter(bonus -> bonus == Bonus.PRODUCTION).count());
    }

    private record Prepared(Map<Cell, CalendarTown> advanced, List<PlannedRelease> releases) {
    }
}
