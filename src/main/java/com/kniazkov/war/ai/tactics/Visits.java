package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.ai.distance.TacticalRoutes.Arrival;
import com.kniazkov.war.core.bonus.Bonus;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.map.MapObject;
import com.kniazkov.war.core.side.Owner;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.core.view.RuinsInspectionView;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Оценивает посещения по тому же снимку, что и захват замков. */
final class Visits {
    private final Position position;
    private final Defense defense;
    private final Set<Cell> reserved;
    private final boolean library;
    private final int sites;

    Visits(Position position, Defense defense, Set<Cell> reserved) {
        this.position = position;
        this.defense = defense;
        this.reserved = reserved;
        var view = position.view;
        sites = view.map().objects(MapObject.Type.RUINS).size();
        library = view.library().isEmpty() && view.map().objects(MapObject.Type.LIBRARY).stream()
                .noneMatch(place -> reserved.contains(place.origin()));
    }

    Optional<Proposal> consider(Company group, Arrival route) {
        var cell = route.cell();
        return position.view.map().objectAt(cell).flatMap(place -> switch (place.type()) {
            case TEMPLE -> temple(group, route);
            case LIBRARY -> library(group, route);
            case RUINS -> ruins(group, route);
            case CASTLE -> Optional.empty();
        }).or(() -> bag(group, route));
    }

    private Optional<Proposal> bag(Company group, Arrival route) {
        var site = route.cell();
        if (route.points() > group.points() || reserved.contains(site)
                || group.order().isPresent() && !group.follows(site)
                || position.view.bag(site) != BagInspectionView.HIDDEN
                || position.view.guardedRuinsCells().contains(site)
                || group.units().stream().noneMatch(unit -> unit.type().canCarryBonuses())
                || !defense.canCollect(group, site)) {
            return Optional.empty();
        }
        // До прибытия виден только значок. Берём нижнюю оценку для одного самого дешёвого бонуса.
        double gain = RuinsForecast.bonus(Bonus.COMMAND_1).spoils();
        double cost = route.points() / (double) group.points();
        return Optional.of(plan(group, route, gain / (1 + cost), 1));
    }

    private Optional<Proposal> temple(Company group, Arrival route) {
        var blessed = group.units().stream().map(unit -> unit.withTempleVisited(route.cell())).toList();
        int gain = strength(blessed) - strength(group.units());
        if (gain == 0) {
            return Optional.empty();
        }
        double value = 1.5 * gain;
        if (route.points() + 2 <= group.points()) {
            value = Math.max(value, assault(group, route, blessed));
        }
        return Optional.of(plan(group, route, value, 1));
    }

    private int strength(List<Unit> troops) {
        return troops.stream().mapToInt(Unit::strength).sum();
    }

    private double assault(Company group, Arrival visit, List<Unit> blessed) {
        var force = Company.of(visit.cell(), blessed, Optional.empty());
        var attacks = position.routes.find(visit.cell(), position.view.observer(), force.profile(),
                blessed.size(), group.points() - visit.points(), false);
        double best = 0;
        for (var entry : attacks) {
            var target = position.target(entry.cell());
            if (target != null && position.view.castle(entry.cell()).isPresent()) {
                var attack = new Assault(target, defense, reserved);
                var after = attack.consider(force, entry.points());
                var direct = new Assault(target, defense, reserved).consider(group, entry.points());
                if (after.score() > direct.score()) {
                    best = Math.max(best, after.score());
                }
            }
        }
        return best;
    }

    private Optional<Proposal> library(Company group, Arrival route) {
        if (!library || group.units().stream().noneMatch(unit -> unit.type().canCarryBonuses())) {
            return Optional.empty();
        }
        int count = position.view.guardedRuinsCells().size();
        if (count == 0 && position.castles().stream().noneMatch(town -> town.owner() == Owner.NEUTRAL)) {
            return Optional.empty();
        }
        double gain = 3 + Math.min(7, count);
        return Optional.of(plan(group, route, gain, 1));
    }

    private Optional<Proposal> ruins(Company group, Arrival route) {
        var info = position.view.ruins(route.cell()).orElseThrow();
        if (info == RuinsInspectionView.TAKEN || reserved.contains(route.cell())) {
            return Optional.empty();
        }
        // Сортировка кандидатов по силе могла изменить порядок рыцарей.
        var knights = position.troops(group.origin()).stream()
                .filter(unit -> group.ids().contains(unit.id()) && unit.type().canCarryBonuses()).toList();
        if (knights.isEmpty()) {
            return Optional.empty();
        }
        var knight = knights.getLast();
        var result = RuinsForecast.estimate(knight, group.units(), info, sites);
        double score = value(knight, result);
        return Optional.of(plan(group, route, score, result.victory()));
    }

    private double value(Unit knight, RuinsForecast result) {
        boolean poor = position.view.gold() < 200;
        double gold = result.gold() / (poor ? 100 : 200) + (poor ? 8 * result.goldChance() : 0);
        double expense = poor ? result.wages() / 4 : 0;
        double loss = knight.bonuses().contains(Bonus.INVULNERABILITY)
                ? Bonus.INVULNERABILITY.value() : 16 + 2 * knight.bonusValue();
        return gold + result.spoils() - expense - loss * (1 - result.victory());
    }

    private Proposal plan(Company group, Arrival route, double benefit, double chance) {
        double delay = Math.max(0, route.points() - group.points()) / (double) group.pace();
        double score = benefit / (1 + delay);
        return new Proposal(group, route.cell(), score, chance, route.points());
    }
}
