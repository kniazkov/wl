package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Свободная часть тыловых гарнизонов, которую можно заменить сильным бойцом для фронта. */
final class RearGuard {
    private static final int KEEP = 1;
    private static final int LIMIT = 3;
    private final List<Saving> groups = new ArrayList<>();

    RearGuard(Position position, Threats threats, Set<UnitId> busy) {
        var enemies = position.opponents();
        for (var site : position.view.ownCastleCells()) {
            var troops = position.troops(site);
            if (troops.size() <= KEEP || !threats.at(site).isEmpty() || near(site, enemies)) {
                continue;
            }
            var idle = troops.stream().filter(unit -> spare(unit, busy))
                    .filter(unit -> position.view.ownUnit(unit.id()).orElseThrow().order().isEmpty())
                    .sorted(Comparator.comparingInt(Unit::strength).thenComparing(Unit::id))
                    .limit(Math.min(LIMIT, troops.size() - KEEP)).toList();
            consider(site, idle);
        }
    }

    private boolean near(Cell site, List<Objective> enemies) {
        for (var enemy : enemies) {
            int dx = Math.abs(site.x() - enemy.cell().x());
            int dy = Math.abs(site.y() - enemy.cell().y());
            if (Math.max(dx, dy) <= 11) {
                return true;
            }
        }
        return false;
    }

    private boolean spare(Unit unit, Set<UnitId> busy) {
        return unit.strength() < Reinforcements.RESERVE && unit.temples().isEmpty()
                && !unit.type().canFly() && !busy.contains(unit.id());
    }

    List<Saving> choices() {
        return groups.stream().sorted(Comparator.comparingInt(Saving::loss)).toList();
    }

    private void consider(Cell site, List<Unit> idle) {
        // Все бойцы одного приказа должны находиться на одной клетке.
        Set<UnitId> ids = new HashSet<>();
        int salary = 0;
        int loss = 0;
        for (var unit : idle) {
            ids.add(unit.id());
            salary += unit.type().salary();
            loss += unit.strength();
            groups.add(new Saving(site, Set.copyOf(ids), salary, loss));
        }
    }

    record Saving(Cell site, Set<UnitId> units, int salary, int loss) {
    }
}
