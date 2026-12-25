package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/** Угроза ближайшего чужого хода. Для города берём самый опасный одиночный удар. */
final class Defense {
    private static final double MAX_RISK = 0.05;
    private final Position position;
    private final boolean blocked;
    private final Map<Cell, List<Raid>> attacks = new HashMap<>();

    Defense(Position position) {
        this.position = position;
        var towns = position.view.ownCastleCells();
        blocked = towns.size() > 1 && position.view.gold() == 0
                && position.town(towns.getFirst()).productionBlocked();
        for (var enemy : position.opponents()) {
            var troops = enemy.units().stream().filter(UnitType::canJoinGarrison)
                    .sorted(Comparator.comparingInt(UnitType::strength).reversed()).toList();
            if (!troops.isEmpty()) {
                consider(enemy, troops.stream().limit(8).toList());
                detachments(enemy, troops);
            }
        }
    }

    private void detachments(Objective enemy, List<UnitType> troops) {
        for (var type : troops.stream().distinct().toList()) {
            var fast = troops.stream().filter(unit -> unit.movement() >= type.movement())
                    .filter(unit -> !type.canFly() || unit.canFly()).limit(8).toList();
            if (fast.size() < Math.min(troops.size(), 8) || troops.size() > 8) {
                consider(enemy, fast);
            }
        }
    }

    private void consider(Objective enemy, List<UnitType> units) {
        var owner = (Side) enemy.owner();
        int points = units.stream().mapToInt(UnitType::movement).min().orElseThrow();
        var profile = profile(units);
        if (!position.view.map().hasGround(enemy.cell()) && profile != MovementProfile.FLIGHT) {
            return;
        }
        var reachable = position.routes.find(enemy.cell(), owner, profile, units.size(), points, false);
        for (var arrival : reachable) {
            var town = position.town(arrival.cell());
            if (town != null) {
                var strike = BattleLine.visible(units, 0);
                var estimate = fight(strike, town, position.troops(town.castle()));
                var raid = new Raid(enemy.cell(), strike, risk(estimate, town));
                attacks.computeIfAbsent(town.castle(), key -> new ArrayList<>()).add(raid);
            }
        }
    }

    private MovementProfile profile(List<UnitType> units) {
        var foot = units.stream().filter(type -> !type.canFly()).toList();
        if (foot.size() < units.size() && foot.size() == 1 && foot.getFirst().canCarryBonuses()) {
            return MovementProfile.FLIGHT;
        }
        var modes = units.stream().map(type -> MovementProfile.of(UnitCatalog.V1, type)).distinct().toList();
        return modes.size() == 1 ? modes.getFirst() : MovementProfile.LAND;
    }

    private BattleEstimate fight(BattleLine attack, OwnCastleView town, List<Unit> units) {
        var defenders = BattleLine.own(units, OptionalInt.of(town.fortification()));
        return BattleEstimate.calculate(List.of(attack), defenders);
    }

    private double risk(BattleEstimate estimate, OwnCastleView town) {
        return estimate.victory().doubleValue() * Objective.transfer(town) + estimate.damage().doubleValue();
    }

    /** Оставляет в досягаемых замках охрану против каждой из одиночных атак. */
    Set<UnitId> reserve() {
        var ids = new HashSet<UnitId>();
        for (var entry : attacks.entrySet()) {
            var town = position.town(entry.getKey());
            var guards = new ArrayList<>(position.troops(town.castle()));
            guards.sort(Comparator.comparingInt(Unit::strength));
            while (!guards.isEmpty() && holds(entry.getValue(), town, guards.subList(1, guards.size()))) {
                guards.removeFirst();
            }
            guards.forEach(unit -> ids.add(unit.id()));
        }
        return Set.copyOf(ids);
    }

    private boolean holds(List<Raid> raids, OwnCastleView town, List<Unit> guards) {
        return !guards.isEmpty() && raids.stream().allMatch(raid ->
                holds(fight(raid.attack(), town, guards), town));
    }

    private boolean holds(BattleEstimate battle, OwnCastleView town) {
        if (battle.victory().signum() == 0) {
            return true;
        }
        // После дезертирства слабый налёт не должен навсегда связать весь оставшийся гарнизон.
        return blocked && battle.victory().doubleValue() <= MAX_RISK
                && risk(battle, town) < battle.loss().doubleValue();
    }

    double reinforcement(Company company, OwnCastleView town) {
        var site = town.castle();
        var raids = attacks.get(site);
        if (raids == null) {
            return 0;
        }
        var defense = new ArrayList<>(position.troops(site));
        defense.addAll(company.units());
        double before = 0;
        double after = 0;
        for (var raid : raids) {
            var reinforced = fight(raid.attack(), town, defense);
            before = Math.max(before, raid.risk());
            after = Math.max(after, risk(reinforced, town));
        }
        return before - after;
    }

    double interception(Cell enemy) {
        double best = 0;
        for (var entry : attacks.entrySet()) {
            double before = 0;
            double remaining = 0;
            for (var raid : entry.getValue()) {
                before = Math.max(before, raid.risk());
                if (!raid.origin().equals(enemy)) {
                    remaining = Math.max(remaining, raid.risk());
                }
            }
            best = Math.max(best, before - remaining);
        }
        return best;
    }

    private record Raid(Cell origin, BattleLine attack, double risk) {
    }
}
