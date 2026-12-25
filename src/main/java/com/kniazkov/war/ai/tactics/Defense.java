package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.OwnCastleView;
import com.kniazkov.war.rules.combat.BattleEstimate;
import com.kniazkov.war.rules.combat.BattleLine;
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
    private final Threats threats;
    private final Map<Cell, List<Raid>> attacks = new HashMap<>();

    Defense(Position position) {
        this.position = position;
        var towns = position.view.ownCastleCells();
        blocked = towns.size() > 1 && position.view.gold() == 0
                && position.town(towns.getFirst()).productionBlocked();
        threats = new Threats(position, false);
        for (var site : towns) {
            var town = position.town(site);
            for (var strike : threats.at(site)) {
                var estimate = fight(strike.attack(), town, position.troops(site));
                var raid = new Raid(strike.origin(), strike.attack(), risk(estimate, town));
                attacks.computeIfAbsent(site, key -> new ArrayList<>()).add(raid);
            }
        }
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
            while (!guards.isEmpty()) {
                if (position.mobilizing && holds(entry.getValue(), town, guards.subList(0, guards.size() - 1))) {
                    guards.removeLast();
                } else if (holds(entry.getValue(), town, guards.subList(1, guards.size()))) {
                    guards.removeFirst();
                } else {
                    break;
                }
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

    /** Ради неизвестного содержимого мешка не оставляем рыцаря под угрозой потери группы. */
    boolean canCollect(Company group, Cell site) {
        if (threats.at(site).isEmpty()) {
            return true;
        }
        var defenders = new ArrayList<>(position.troops(site));
        defenders.addAll(group.units());
        var town = position.town(site);
        var walls = town == null ? OptionalInt.empty() : OptionalInt.of(town.fortification());
        var line = BattleLine.own(defenders, walls);
        return threats.at(site).stream().allMatch(strike ->
                BattleEstimate.calculate(List.of(strike.attack()), line).victory().signum() == 0);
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

    List<Threats.Support> reserves(Cell site) {
        return threats.reserves(site);
    }

    /** Не складываем две оценки за предотвращение одного и того же удара. */
    Set<Cell> interests(Cell site) {
        var related = new HashSet<Cell>();
        related.add(site);
        for (var entry : attacks.entrySet()) {
            for (var raid : entry.getValue()) {
                if (entry.getKey().equals(site)) {
                    related.add(raid.origin());
                } else if (raid.origin().equals(site)) {
                    related.add(entry.getKey());
                }
            }
        }
        return Set.copyOf(related);
    }

    private record Raid(Cell origin, BattleLine attack, double risk) {
    }
}
