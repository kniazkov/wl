package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.Coasts;
import com.kniazkov.war.ai.distance.FerryRoutes;
import com.kniazkov.war.ai.distance.FerryRoutes.Crossing;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.stack.UnitStack;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Подбирает десант и сравнивает доступные ему цели по обе стороны пролива. */
final class Expedition {
    private final Position position;
    private final Coasts coasts;
    private final List<Objective> towns;
    private final FerryRoutes routes;

    Expedition(Position position, Coasts coasts, FerryRoutes routes) {
        this.position = position;
        this.coasts = coasts;
        this.routes = routes;
        towns = position.castles();
    }

    Optional<Crossing> destination(Vessel ship) {
        var force = Company.of(ship.cell(), ship.passengers(), Optional.empty());
        var best = Optional.<Crossing>empty();
        double maximum = 0;
        for (var target : towns) {
            var route = routes.to(target.cell());
            if (route.isPresent()) {
                double score = value(force, target, route.orElseThrow());
                if (score > maximum) {
                    maximum = score;
                    best = route;
                }
            }
        }
        return best;
    }

    Optional<Pickup> pickup(Set<UnitId> excluded) {
        var best = Optional.<Pickup>empty();
        double maximum = 0;
        for (var site : position.view.ownStackCells()) {
            var route = routes.to(site);
            if (route.isEmpty() || !position.view.map().hasGround(site)) {
                continue;
            }
            var candidates = recruits(site, excluded);
            var path = route.orElseThrow();
            for (int size : loads(candidates.size(), path)) {
                var force = Company.of(site, candidates.subList(0, size), Optional.empty());
                double score = benefit(force) / delay(path);
                if (score > maximum) {
                    maximum = score;
                    best = Optional.of(new Pickup(force, path));
                }
            }
        }
        return best;
    }

    private List<Integer> loads(int count, Crossing path) {
        if (count == 0) {
            return List.of();
        }
        if (path.sailing() > 0) {
            return List.of(count);
        }
        return towns.stream().map(town -> routes.to(town.cell())).flatMap(Optional::stream)
                .map(route -> Math.min(count, route.seats())).filter(size -> size > 0)
                .distinct().sorted(Comparator.reverseOrder()).toList();
    }

    private List<Unit> recruits(Cell site, Set<UnitId> excluded) {
        return position.troops(site).stream().filter(unit -> unit.type().canJoinGarrison())
                .filter(unit -> !excluded.contains(unit.id()))
                .sorted(Comparator.comparingInt(Unit::strength).reversed().thenComparing(Unit::id))
                .limit(UnitStack.FIELD_LIMIT - 1).toList();
    }

    private double benefit(Company force) {
        if (force.profile() == MovementProfile.FLIGHT) {
            return 0;
        }
        double maximum = 0;
        for (var target : towns) {
            if (coasts.connected(force.origin(), target.cell())) {
                if (target.owner() instanceof Side && gain(force, target) > 0) {
                    return 0;
                }
            } else {
                var route = routes.to(target.cell());
                if (route.isPresent() && route.orElseThrow().seats() >= force.units().size()) {
                    maximum = Math.max(maximum, value(force, target, route.orElseThrow()));
                }
            }
        }
        return maximum;
    }

    private double value(Company group, Objective town, Crossing path) {
        return gain(group, town) / delay(path);
    }

    private double delay(Crossing path) {
        return 1 + path.sailing() / 20.0 + path.walking() / 10.0;
    }

    private double gain(Company force, Objective town) {
        var waves = List.of(force.attack());
        var fight = BattleEstimate.calculate(waves, town.defense());
        return fight.victory().signum() == 0 ? 0 : town.gain(fight, 0, waves);
    }

    record Pickup(Company force, Crossing path) {
    }
}
