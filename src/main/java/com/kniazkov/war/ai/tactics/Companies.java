package com.kniazkov.war.ai.tactics;

import com.kniazkov.war.core.command.MoveOrder;
import com.kniazkov.war.core.map.Cell;
import com.kniazkov.war.core.unit.Unit;
import com.kniazkov.war.core.unit.UnitCatalog;
import com.kniazkov.war.core.unit.UnitId;
import com.kniazkov.war.core.view.OrderView;
import com.kniazkov.war.rules.movement.MovementProfile;
import com.kniazkov.war.rules.movement.StackSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Прежние приказы и свободные группы. Гарнизон можно вывести несколькими волнами. */
final class Companies {
    private final Position position;
    private final Set<UnitId> used;
    private final Set<UnitId> guards;

    Companies(Position position, Set<UnitId> used, Defense defense) {
        this.position = position;
        this.used = used;
        guards = defense.reserve();
    }

    List<Company> available() {
        var assigned = new HashSet<>(used);
        assigned.addAll(guards);
        var result = new ArrayList<Company>();
        for (var entry : position.view.ownOrders()) {
            var members = entry.order().members();
            if (Collections.disjoint(members, assigned)) {
                add(result, entry.origin(), assigned(entry), Optional.of(entry.order()));
            }
            assigned.addAll(members);
        }
        for (var cell : position.view.ownStackCells()) {
            recruit(result, cell, assigned);
        }
        return List.copyOf(result);
    }

    boolean canDepart(Company group) {
        return Collections.disjoint(group.ids(), guards);
    }

    List<Unit> assigned(OrderView entry) {
        return position.troops(entry.origin()).stream()
                .filter(unit -> entry.order().members().contains(unit.id())).toList();
    }

    private void recruit(List<Company> result, Cell cell, Set<UnitId> assigned) {
        var troops = position.troops(cell).stream()
                .filter(unit -> unit.type().canJoinGarrison()
                        && (unit.remainingMovement() > 0 || unit.type().canCarryBonuses()))
                .filter(unit -> !assigned.contains(unit.id()))
                .sorted(Comparator.comparingInt(Unit::strength).reversed()).toList();
        if (troops.size() == 1 && position.town(cell) != null && position.troops(cell).size() == 1
                && !troops.getFirst().type().canCarryBonuses()) {
            return;
        }
        for (int i = 0; i < troops.size(); i += 8) {
            var group = troops.subList(i, Math.min(i + 8, troops.size()));
            add(result, cell, group, Optional.empty());
            var flyers = group.stream().filter(unit -> unit.type().canFly()).toList();
            if (!flyers.isEmpty() && flyers.size() < group.size()) {
                var riders = group.stream().filter(unit -> unit.type().canCarryBonuses()).limit(1).toList();
                var wing = new ArrayList<>(flyers);
                wing.addAll(riders);
                if (wing.size() < group.size()) {
                    add(result, cell, wing, Optional.empty());
                }
            }
        }
    }

    private void add(List<Company> result, Cell cell, List<Unit> troops, Optional<MoveOrder> order) {
        if (troops.isEmpty()) {
            return;
        }
        var company = Company.of(cell, troops, order);
        if (company.points() == 0) {
            return;
        }
        if (position.view.map().hasGround(cell)) {
            result.add(company);
        } else if (company.profile() == MovementProfile.FLIGHT && mayLeave(company)) {
            result.add(company);
        }
    }

    private boolean mayLeave(Company company) {
        var site = company.origin();
        var rest = position.troops(site).stream().filter(unit -> !company.ids().contains(unit.id())).toList();
        return StackSupport.INSTANCE.unsupported(position.view.map(), UnitCatalog.V1, site, rest).isEmpty();
    }
}
