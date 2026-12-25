package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.side.Side;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitType;
import com.kniazkov.war.core.view.BagInspectionView;
import com.kniazkov.war.rules.combat.BattleLine;
import com.kniazkov.war.rules.movement.MovementProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Доступные противнику удары с учётом видимого состава, местности и занятого пути. */
final class Threats {
    private final Position position;
    private final boolean forecast;
    private final Map<Cell, List<Strike>> targets = new LinkedHashMap<>();
    private final Map<Cell, List<Support>> reserves = new LinkedHashMap<>();

    Threats(Position position, boolean forecast) {
        this.position = position;
        this.forecast = forecast;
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
        var routes = position.routes;
        var reachable = forecast
                ? routes.twoTurns(enemy.cell(), owner, profile, units.size(), points)
                : routes.find(enemy.cell(), owner, profile, units.size(), points, false);
        for (var arrival : reachable) {
            if (position.town(arrival.cell()) != null || threatensBag(arrival.cell())) {
                int moves = arrival.points() <= points ? 1 : 2;
                var strike = new Strike(enemy.cell(), owner, moves, BattleLine.visible(units, 0),
                        units.stream().mapToInt(UnitType::strength).sum());
                targets.computeIfAbsent(arrival.cell(), key -> new ArrayList<>()).add(strike);
            } else if (canReturn(enemy, arrival.cell())) {
                var support = new Support(enemy.cell(), units);
                reserves.computeIfAbsent(arrival.cell(), key -> new ArrayList<>()).add(support);
            }
        }
    }

    private boolean threatensBag(Cell cell) {
        return !forecast && position.target(cell) == null && position.view.bag(cell) != BagInspectionView.ABSENT;
    }

    private boolean canReturn(Objective enemy, Cell town) {
        return !forecast && position.opposingCastle(town) && position.target(town).owner() == enemy.owner()
                && !position.opposingCastle(enemy.cell()) && position.view.map().hasGround(enemy.cell());
    }

    List<Support> reserves(Cell town) {
        return reserves.getOrDefault(town, List.of());
    }

    record Support(Cell origin, List<UnitType> units) {
    }

    private MovementProfile profile(List<UnitType> units) {
        var foot = units.stream().filter(type -> !type.canFly()).toList();
        if (foot.size() < units.size() && foot.size() == 1 && foot.getFirst().canCarryBonuses()) {
            return MovementProfile.FLIGHT;
        }
        var modes = units.stream().map(type -> MovementProfile.of(UnitCatalog.V1, type)).distinct().toList();
        return modes.size() == 1 ? modes.getFirst() : MovementProfile.LAND;
    }

    List<Strike> at(Cell town) {
        return targets.getOrDefault(town, List.of());
    }

    record Strike(Cell origin, Side owner, int moves, BattleLine attack, int strength) {
    }
}
